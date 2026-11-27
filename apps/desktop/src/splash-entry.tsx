import React, { useEffect, useState } from 'react';
import ReactDOM from 'react-dom/client';
import { LiquidGlassLogo } from './components/liquid-glass-logo';
import { KLIE_LOGO_DATA_URL } from './logo-data';

function SplashApp() {
  const [theme, setTheme] = useState<'light' | 'dark'>('dark');

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const themeParam = params.get('theme');
    if (themeParam === 'light' || themeParam === 'dark') {
      setTheme(themeParam);
    } else if (window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches) {
      setTheme('light');
    }
  }, []);

  const bgColor = theme === 'light' ? '#F4F4F6' : '#000000';

  useEffect(() => {
    // Notify Android container that WebGL animation is ready to display
    const checkReady = setInterval(() => {
      const el = document.querySelector('.liquid-glass-logo[data-liquid-glass-ready]');
      if (el) {
        clearInterval(checkReady);
        if ((window as any).AndroidBridge && (window as any).AndroidBridge.onReady) {
          (window as any).AndroidBridge.onReady();
        }
      }
    }, 50);
    return () => clearInterval(checkReady);
  }, []);

  return (
    <div style={{
      width: '100vw',
      height: '100vh',
      backgroundColor: bgColor,
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'center',
      overflow: 'hidden'
    }}>
      <LiquidGlassLogo
        logo={KLIE_LOGO_DATA_URL}
        ending="logo"
        tile={false}
        theme={theme}
        background={bgColor}
        style={{ width: '100vw', height: 480 }}
      />
    </div>
  );
}

const root = ReactDOM.createRoot(document.getElementById('root') as HTMLElement);
root.render(<SplashApp />);
