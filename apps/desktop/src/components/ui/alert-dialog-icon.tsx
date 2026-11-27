import { Trash2 } from "lucide-react"

import {
    AlertDialog,
    AlertDialogAction,
    AlertDialogCancel,
    AlertDialogContent,
    AlertDialogDescription,
    AlertDialogFooter,
    AlertDialogHeader,
    AlertDialogTitle,
    AlertDialogTrigger,
} from "@/components/ui/alert-dialog"
import { Button } from "@/components/ui/button"

export function Component({ onConfirm, trigger }: { onConfirm?: () => void; trigger?: React.ReactNode }) {
    return (
        <AlertDialog>
            <AlertDialogTrigger asChild>
                {trigger || <Button>Icon Dialog</Button>}
            </AlertDialogTrigger>
            <AlertDialogContent className="bg-surface-900 border border-border-subtle/30 text-text-high rounded-xl max-w-md p-6">
                <AlertDialogHeader>
                    <div className="flex items-center gap-2 text-rose-400">
                        <Trash2 className="h-5 w-5 " />
                        <AlertDialogTitle className="text-lg font-bold">Delete Account</AlertDialogTitle>
                    </div>
                    <AlertDialogDescription className="text-xs text-text-muted mt-2 font-medium leading-relaxed">
                        This action cannot be undone. This will permanently delete your account and remove your data from our
                        servers.
                    </AlertDialogDescription>
                </AlertDialogHeader>
                <AlertDialogFooter className="mt-6 flex gap-2 justify-end">
                    <AlertDialogCancel className="bg-transparent border border-border-subtle/20 hover:bg-white/5 text-text-muted hover:text-text-high px-4 py-2 rounded-xl text-xs font-bold transition">Cancel</AlertDialogCancel>
                    <AlertDialogAction onClick={onConfirm} className="bg-rose-500 hover:bg-rose-600 text-white px-4 py-2 rounded-xl text-xs font-bold transition">Delete</AlertDialogAction>
                </AlertDialogFooter>
            </AlertDialogContent>
        </AlertDialog>
    )
}
