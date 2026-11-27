// JNI bridge: llama.cpp (CPU-only) for Klie.
//
// Design: one loaded model per process (handle = pointer to Session).
// Generation is synchronous on the calling thread and streams pieces back
// through the Java TokenCallback. All heavy work must be called off the UI
// thread from Kotlin. Any failure is reported as java.io.IOException (never
// a native abort) so the app can fall back / show an error instead of dying.
//
// Pinned against llama.cpp b11239 headers (common.h, sampling.h, llama.h).

#include <jni.h>

#include <atomic>
#include <csignal>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <dlfcn.h>
#include <fcntl.h>
#include <string>
#include <unistd.h>
#include <unwind.h>
#include <utility>
#include <vector>

#include "llama.h"
#include "common.h"
#include "sampling.h"

namespace {

// Death-note writer: when the loader dies natively (SIGILL/SIGSEGV/…)
// inside llama.cpp there is no Java exception — the :llama process just
// vanishes. This async-signal-safe handler appends the signal + current
// stage to the shared engine log (open/write only) before dying, so the
// log tells us WHERE and HOW it died instead of going silent.
int g_log_fd = -1;
const char * g_stage = "idle";

void log_raw(const char * msg, size_t n) {
    if (g_log_fd >= 0 && msg) {
        ssize_t w = 0;
        while (w < (ssize_t) n) {
            ssize_t r = write(g_log_fd, msg + w, n - (size_t) w);
            if (r <= 0) break;
            w += r;
        }
    }
}

struct BT {
    void * pcs[16];
    int count = 0;
};

_Unwind_Reason_Code bt_trace(struct _Unwind_Context * ctx, void * arg) {
    BT * bt = static_cast<BT *>(arg);
    if (bt->count < 16) {
        bt->pcs[bt->count++] = reinterpret_cast<void *>(_Unwind_GetIP(ctx));
        return _URC_NO_REASON;
    }
    return _URC_END_OF_STACK;
}

void log_hex(uintptr_t v) {
    char buf[20];
    buf[0] = '0'; buf[1] = 'x';
    for (int i = 0; i < 16; ++i) {
        int nib = (int) ((v >> (60 - 4 * i)) & 0xF);
        buf[2 + i] = (char) (nib < 10 ? '0' + nib : 'a' + nib - 10);
    }
    buf[18] = '\n'; buf[19] = '\0';
    log_raw(buf, 19);
}

// Base address of our own library, so absolute crash PCs can be turned
// into file offsets and symbolized on the build machine (open/read only).
void log_lib_base() {
    int fd = open("/proc/self/maps", O_RDONLY | O_CLOEXEC);
    if (fd < 0) return;
    char chunk[2048];
    char line[2048];
    int llen = 0;
    ssize_t r;
    while ((r = read(fd, chunk, sizeof(chunk))) > 0) {
        for (ssize_t i = 0; i < r; ++i) {
            char c = chunk[(size_t) i];
            if (c == '\n') {
                line[llen] = '\0';
                // First executable mapping of each inference lib:
                // "addr-addr r-xp ... libllama.so" etc.
                const bool ours =
                    strstr(line, "libklie-llama.so") || strstr(line, "libllama") ||
                    strstr(line, "libggml") || strstr(line, "libomp.so");
                if (ours && strstr(line, " r-xp ")) {
                    log_raw("[llama] MAP ", 12);
                    log_raw(line, (size_t) llen);
                    log_raw("\n", 1);
                }
                llen = 0;
            } else if (llen < (int) sizeof(line) - 1) {
                line[llen++] = c;
            }
        }
    }
    close(fd);
}

void death_note(int signo) {
    const char * name = "UNKNOWN";
    switch (signo) {
        case SIGILL:  name = "SIGILL";  break;
        case SIGSEGV: name = "SIGSEGV"; break;
        case SIGBUS:  name = "SIGBUS";  break;
        case SIGABRT: name = "SIGABRT"; break;
        case SIGFPE:  name = "SIGFPE";  break;
        default: break;
    }
    char buf[160];
    int n = snprintf(buf, sizeof(buf),
        "[llama] NATIVE SIGNAL %s stage=%s (process dying)\n", name, g_stage);
    if (n > 0) log_raw(buf, (size_t) n);
    log_lib_base();
    BT bt;
    _Unwind_Backtrace(bt_trace, &bt);
    for (int i = 0; i < bt.count; ++i) {
        // Resolve to library + file offset in-handler: absolute PCs are
        // useless under ASLR, and /proc maps parsing can miss long paths.
        Dl_info info;
        const char * fname = nullptr;
        uintptr_t off = 0;
        if (dladdr(bt.pcs[i], &info) && info.dli_fname && info.dli_fbase) {
            fname = info.dli_fname;
            off = (uintptr_t) bt.pcs[i] - (uintptr_t) info.dli_fbase;
        }
        char fb[32];
        int m = snprintf(fb, sizeof(fb), "[llama] BT#%d off=", i);
        if (m > 0) log_raw(fb, (size_t) m);
        log_hex(off);
        if (fname) {
            // Basename only: full APK paths are long and add no signal.
            const char * base = strrchr(fname, '/');
            base = base ? base + 1 : fname;
            // Strip "base.apk!/" prefix form: keep tail after '!'.
            const char * bang = strrchr(base, '!');
            if (bang) base = bang + 1;
            while (*base == '/') ++base;
            log_raw("  ", 2);
            log_raw(base, strlen(base));
            log_raw("\n", 1);
        } else {
            log_raw("  pc=", 5);
            log_hex((uintptr_t) bt.pcs[i]);
        }
    }
    // Die as before — do not swallow the signal.
    signal(signo, SIG_DFL);
    raise(signo);
}

void install_death_notes() {
    static bool done = false;
    if (done) return;
    done = true;
    const int sigs[] = { SIGILL, SIGSEGV, SIGBUS, SIGABRT, SIGFPE };
    for (int s : sigs) signal(s, death_note);
}

struct Session {
    common_init_result_ptr init;
    common_sampler * sampler = nullptr;
    std::atomic<bool> cancelled{false};
    std::vector<llama_token> last_tokens;
};

Session * to_session(jlong h) {
    return reinterpret_cast<Session *>(h);
}

void throw_io(JNIEnv * env, const std::string & msg) {
    jclass cls = env->FindClass("java/io/IOException");
    if (cls != nullptr) {
        env->ThrowNew(cls, msg.c_str());
    }
}

std::string jstr(JNIEnv * env, jstring s) {
    if (s == nullptr) {
        return std::string();
    }
    const char * c = env->GetStringUTFChars(s, nullptr);
    std::string out = c ? c : "";
    if (c) {
        env->ReleaseStringUTFChars(s, c);
    }
    return out;
}

// ChatML fallback (Qwen family), used only if the embedded template
// cannot be applied (llama_chat_apply_template supports a fixed template
// list). Our models ship embedded templates, so this rarely runs.
std::string chatml_fallback(
        const std::string & sys,
        const std::vector<std::pair<std::string, std::string>> & hist,
        const std::string & user) {
    std::string p = "<|im_start|>system\n" + sys + "<|im_end|>\n";
    for (const auto & m : hist) {
        const std::string role = (m.first == "assistant") ? "assistant" : "user";
        p += "<|im_start|>" + role + "\n" + m.second + "<|im_end|>\n";
    }
    p += "<|im_start|>user\n" + user + "<|im_end|>\n<|im_start|>assistant\n";
    return p;
}

void quiet_logs() {
    llama_log_set([](enum ggml_log_level, const char *, void *) {}, nullptr);
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_revtechcompany_klie_data_LlamaEngine_nativeSetLogPath(
        JNIEnv * env, jobject /*thiz*/, jstring jpath) {
    install_death_notes();
    const std::string path = jstr(env, jpath);
    if (path.empty()) return;
    int fd = open(path.c_str(), O_WRONLY | O_CREAT | O_APPEND | O_CLOEXEC, 0644);
    if (fd >= 0) {
        if (g_log_fd >= 0) close(g_log_fd);
        g_log_fd = fd;
    }
}

JNIEXPORT jlong JNICALL
Java_com_revtechcompany_klie_data_LlamaEngine_nativeLoad(
        JNIEnv * env, jobject /*thiz*/, jstring jpath, jint nctx, jint nthreads) {
    quiet_logs();
    install_death_notes();
    g_stage = "model_load";
    // CPU feature report: shows exactly which SIMD kernels llama.cpp thinks
    // this chip supports (dotprod/i8mm/…). Lands in the engine log BEFORE a
    // potential SIGILL, so a wrong dispatch is visible after death.
    {
        std::string info = std::string("[llama] sysinfo: ") + llama_print_system_info() + "\n";
        log_raw(info.c_str(), info.size());
    }
    const std::string path = jstr(env, jpath);
    if (path.empty()) {
        throw_io(env, "llama.cpp: empty model path.");
        return 0;
    }

    common_params params;
    params.model.path = path;
    params.n_ctx = nctx > 0 ? nctx : 2048;
    params.cpuparams.n_threads = nthreads > 0 ? nthreads : 4;
    // Batch pool threads default to -1 ("same as main") in common_params,
    // but nothing resolves that before common_threadpools::init: a -1 leaks
    // into ggml_threadpool_new_impl, workers_size becomes astronomic,
    // the malloc fails, and memset(NULL) dies with SIGSEGV mid-load.
    // The CLI never hits this because arg parsing resolves it — the JNI
    // bridge bypasses parsing, so resolve it here (mirrors common.cpp).
    if (params.cpuparams_batch.n_threads == -1) {
        params.cpuparams_batch.n_threads = params.cpuparams.n_threads;
    }
    params.n_gpu_layers = 0; // CPU-only: maximum device compatibility
    params.embedding = false;
    // Q8_0 KV cache quant: halves the cache bandwidth that bottlenecks
    // decode on phone CPUs (decode is memory-bound, not compute-bound).
    // Negligible quality impact, large speed impact. Required at 2048 ctx
    // on 4 GB phones: an F16 cache for the 3B model would hold ~500MB+ and
    // OOM-kill pressured phones. Flash attention stays AUTO
    // (it already enables itself on NEON when the model supports it).
    params.cache_type_k = GGML_TYPE_Q4_0;
    params.cache_type_v = GGML_TYPE_Q4_0;
    // Small physical batches: each forward pass's activation peak scales
    // with the batch, and on-device the prefill spike is what gets the
    // process LMK-killed. 512 matches the Kotlin-side chunking.
    params.n_batch = 512;
    params.n_ubatch = 512;
    // No warmup run: it does a full forward pass at load whose memory peak
    // can get the process killed on pressured phones. First tokens are a
    // little slower instead — no spike.
    params.warmup = false;
    // mmap stays at its default (on): weights are paged in, never fully
    // resident up front. mlock stays off (would pin gigabytes).
    params.sampling.temp = 0.65f;
    params.sampling.top_k = 30;
    params.sampling.top_p = 0.85f;
    params.sampling.min_p = 0.05f;
    // Qwen2.5-RP-friendly sampling: below the stock Qwen card
    // (temp 0.7 / top_p 0.8 / top_k 20) would be flatter, above it (1.0+)
    // rambles on 3B. 0.8/40/0.9 keeps roleplay vivid without drifting.
    // Anti-loop: without a repeat penalty small on-device models get stuck
    // re-emitting the same phrase forever (unbounded message). 1.18 over
    // the last 64 tokens breaks loops without dulling roleplay. (A second
    // guard lives Kotlin-side in LlamaEngine, which cancels on token
    // repetition.)
    params.sampling.penalty_repeat = 1.1f;
    params.sampling.penalty_last_n = 64;

    common_init_result_ptr res;
    try {
        res = common_init_from_params(params);
    } catch (const std::exception & e) {
        throw_io(env, std::string("llama.cpp: load failed: ") + e.what());
        g_stage = "idle";
        return 0;
    } catch (...) {
        throw_io(env, "llama.cpp: load failed (unknown error).");
        g_stage = "idle";
        return 0;
    }
    if (!res || !res->model() || !res->context()) {
        throw_io(env, "llama.cpp: load failed (null model/context).");
        g_stage = "idle";
        return 0;
    }

    common_sampler * smpl = nullptr;
    try {
        smpl = common_sampler_init(res->model(), params.sampling);
    } catch (...) {
        smpl = nullptr;
    }
    if (!smpl) {
        throw_io(env, "llama.cpp: sampler init failed.");
        g_stage = "idle";
        return 0;
    }

    Session * s = new (std::nothrow) Session();
    if (!s) {
        common_sampler_free(smpl);
        throw_io(env, "llama.cpp: out of memory.");
        return 0;
    }
    s->init = std::move(res);
    s->sampler = smpl;
    g_stage = "idle";
    return reinterpret_cast<jlong>(s);
}

JNIEXPORT void JNICALL
Java_com_revtechcompany_klie_data_LlamaEngine_nativeUnload(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong h) {
    Session * s = to_session(h);
    if (!s) {
        return;
    }
    if (s->sampler) {
        common_sampler_free(s->sampler);
        s->sampler = nullptr;
    }
    // init destructor frees context + model.
    delete s;
}

JNIEXPORT void JNICALL
Java_com_revtechcompany_klie_data_LlamaEngine_nativeCancel(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong h) {
    Session * s = to_session(h);
    if (s) {
        s->cancelled.store(true);
    }
}

JNIEXPORT jint JNICALL
Java_com_revtechcompany_klie_data_LlamaEngine_nativeGenerate(
        JNIEnv * env, jobject /*thiz*/, jlong h,
        jstring jsys, jobjectArray jroles, jobjectArray jtexts,
        jstring juser, jint maxTokens, jobject cb) {
    Session * s = to_session(h);
    if (!s || !s->init || !s->sampler) {
        throw_io(env, "llama.cpp: engine not loaded.");
        return -1;
    }
    llama_context * ctx = s->init->context();
    llama_model * model = s->init->model();
    const llama_vocab * vocab = llama_model_get_vocab(model);
    if (!ctx || !model || !vocab) {
        throw_io(env, "llama.cpp: engine in bad state.");
        return -1;
    }

    jclass cbCls = env->GetObjectClass(cb);
    jmethodID onToken = cbCls ? env->GetMethodID(cbCls, "onToken", "(Ljava/lang/String;)V") : nullptr;
    if (!onToken) {
        throw_io(env, "llama.cpp: bad token callback.");
        return -1;
    }

    g_stage = "generate";
    const std::string sys = jstr(env, jsys);
    const std::string user = jstr(env, juser);
    std::vector<std::pair<std::string, std::string>> hist;
    if (jroles && jtexts) {
        const jsize n = std::min(env->GetArrayLength(jroles), env->GetArrayLength(jtexts));
        for (jsize i = 0; i < n; ++i) {
            auto jr = (jstring) env->GetObjectArrayElement(jroles, i);
            auto jt = (jstring) env->GetObjectArrayElement(jtexts, i);
            hist.emplace_back(jstr(env, jr), jstr(env, jt));
            env->DeleteLocalRef(jr);
            env->DeleteLocalRef(jt);
        }
    }

    // Fresh turn: reset sampler + cancel flag (KV cache prefix reuse happens after tokenization).
    s->cancelled.store(false);
    common_sampler_reset(s->sampler);

    // If caller provided an already-structured prompt (RT1-Nano structural format starting with <|sys_anchor|>),
    // skip chat template wrapping and use raw prompt directly.
    std::string prompt;
    if (sys.rfind("<|sys_anchor|>", 0) == 0) {
        prompt = sys;
    } else {
        // Apply the model's embedded chat template (Qwen/Nano families supported).
        std::vector<std::string> storage;
        storage.reserve(2 + hist.size() * 2);
        std::vector<llama_chat_message> msgs;
        storage.push_back("system"); storage.push_back(sys);
        msgs.push_back({storage[0].c_str(), storage[1].c_str()});
        for (const auto & m : hist) {
            storage.push_back(m.first == "assistant" ? "assistant" : "user");
            storage.push_back(m.second);
            msgs.push_back({storage[storage.size() - 2].c_str(), storage[storage.size() - 1].c_str()});
        }
        storage.push_back("user"); storage.push_back(user);
        msgs.push_back({storage[storage.size() - 2].c_str(), storage[storage.size() - 1].c_str()});

        size_t total_chars = sys.size() + user.size() + 64;
        for (const auto & m : hist) {
            total_chars += m.second.size() + 32;
        }
        const char * tmpl = llama_model_chat_template(model, nullptr);
        if (tmpl) {
            std::vector<char> buf(2 * total_chars + 1024);
            int32_t n = llama_chat_apply_template(
                tmpl, msgs.data(), msgs.size(), /*add_ass*/ true, buf.data(), (int32_t) buf.size());
            if (n > 0 && (size_t) n < buf.size()) {
                prompt.assign(buf.data(), (size_t) n);
            } else if (n > 0) {
                buf.resize((size_t) n + 1);
                n = llama_chat_apply_template(
                    tmpl, msgs.data(), msgs.size(), true, buf.data(), (int32_t) buf.size());
                if (n > 0) {
                    prompt.assign(buf.data(), (size_t) n);
                }
            }
        }
        if (prompt.empty()) {
            prompt = chatml_fallback(sys, hist, user);
        }
    }

    std::vector<llama_token> prompt_tokens;
    try {
        prompt_tokens = common_tokenize(ctx, prompt, /*add_special*/ true, /*parse_special*/ true);
    } catch (const std::exception & e) {
        throw_io(env, std::string("llama.cpp: tokenize failed: ") + e.what());
        g_stage = "idle";
        return -1;
    }
    if (prompt_tokens.empty()) {
        throw_io(env, "llama.cpp: empty prompt.");
        g_stage = "idle";
        return -1;
    }

    // KV Cache Prefix Reuse: keep common prefix (e.g. <|sys_anchor|> + character card),
    // evict only the changing tail (<|location|>, <|memory|>, <|user|>, previous output).
    size_t common_prefix = 0;
    const size_t min_len = std::min(s->last_tokens.size(), prompt_tokens.size());
    while (common_prefix < min_len && s->last_tokens[common_prefix] == prompt_tokens[common_prefix]) {
        ++common_prefix;
    }
    // Always re-evaluate at least the last prompt token so logits are ready for sampling.
    if (common_prefix == prompt_tokens.size() && common_prefix > 0) {
        --common_prefix;
    }
    if (common_prefix > 0) {
        llama_memory_seq_rm(llama_get_memory(ctx), 0, (llama_pos) common_prefix, -1);
    } else {
        llama_memory_clear(llama_get_memory(ctx), true);
    }
    s->last_tokens = prompt_tokens;

    // Prefill in chunks; abort cleanly on cancel. 512 keeps each forward
    // pass's activation peak small on phone CPUs — a full-prompt prefill
    // spike is what LMK-kills pressured/old phones before the first token.
    const size_t n_batch = 512;
    for (size_t off = common_prefix; off < prompt_tokens.size(); off += n_batch) {
        if (s->cancelled.load()) {
            g_stage = "idle";
            return 0;
        }
        const size_t n = std::min(n_batch, prompt_tokens.size() - off);
        llama_batch batch = llama_batch_get_one(prompt_tokens.data() + off, (int32_t) n);
        if (llama_decode(ctx, batch) != 0) {
            throw_io(env, "llama.cpp: prefill failed (context too long?).");
            g_stage = "idle";
            return -1;
        }
    }

    const int max_n = maxTokens > 0 ? maxTokens : 768;
    int generated = 0;
    for (int i = 0; i < max_n; ++i) {
        if (s->cancelled.load()) {
            break;
        }
        const llama_token tok = common_sampler_sample(s->sampler, ctx, -1);
        common_sampler_accept(s->sampler, tok, /*is_generated*/ true);
        if (llama_vocab_is_eog(vocab, tok)) {
            break;
        }

        // Check if token is a control or stop token (using piece with special=true)
        if (llama_vocab_is_control(vocab, tok)) {
            const std::string specPiece = common_token_to_piece(ctx, tok, /*special*/ true);
            if (specPiece == "<|im_end|>" || specPiece == "<|end_of_turn|>" ||
                specPiece == "<|end_segment|>" || specPiece == "<|user|>" ||
                specPiece == "<|bot|>" || specPiece == "[INST]" || specPiece == "</s>") {
                break;
            }
            // If this is an agentic tag (e.g. <|memory_delta|>, <|rag_query|>, <|end_rag|>, <|end_delta|>),
            // emit it so Rt1StreamParser can parse agentic flow!
            if (!specPiece.empty() && specPiece.rfind("<|", 0) == 0) {
                jstring jt = env->NewStringUTF(specPiece.c_str());
                if (jt) {
                    env->CallVoidMethod(cb, onToken, jt);
                    env->DeleteLocalRef(jt);
                } else if (env->ExceptionCheck()) {
                    env->ExceptionClear();
                }
            }
            continue; // Skip emitting other non-printable control tokens
        }

        const std::string piece = common_token_to_piece(ctx, tok, /*special*/ false);
        if (piece.empty()) {
            continue;
        }
        if (piece == "<|im_end|>" || piece == "<|end_of_turn|>" || piece == "<|end_segment|>" || piece == "<|user|>" || piece == "<|bot|>") {
            break;
        }
        // Stop early if model tries to hallucinate subsequent user prompt or turns
        if (piece == "\nUser:" || piece == "\nuser:" || piece == "[INST]") {
            break;
        }
        if (piece.empty()) {
            continue;
        }
        if (!piece.empty()) {
            jstring jt = env->NewStringUTF(piece.c_str());
            if (jt) {
                env->CallVoidMethod(cb, onToken, jt);
                env->DeleteLocalRef(jt);
            } else if (env->ExceptionCheck()) {
                env->ExceptionClear(); // split multibyte fragment: skip it
            }
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                break;
            }
        }
        llama_token t = tok;
        llama_batch batch = llama_batch_get_one(&t, 1);
        if (llama_decode(ctx, batch) != 0) {
            break;
        }
        ++generated;
    }
    g_stage = "idle";
    return generated;
}

} // extern "C"
