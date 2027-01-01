import React from 'react';
import { createRoot } from 'react-dom/client';
import { Capacitor } from '@capacitor/core';
import { StatusBar, Style } from '@capacitor/status-bar';
import { App } from './App';
import './design-system.css';
import './style.css';
if (Capacitor.isNativePlatform()) {
  void StatusBar.setOverlaysWebView({ overlay: false }).catch(() => undefined);
  void StatusBar.setBackgroundColor({ color: '#08090B' }).catch(() => undefined);
  void StatusBar.setStyle({ style: Style.Dark }).catch(() => undefined);
}
const root = document.documentElement;
function applyPhone() {
  const dev = Math.min(screen.width || 9999, screen.height || 9999);
  const phone = dev <= 700 || innerWidth <= 700;
  root.classList.toggle('ph', phone);
}
applyPhone();
addEventListener('resize', applyPhone);
const mount = document.getElementById('root');
if (!mount) throw new Error('Missing #root mount element');
createRoot(mount).render(<React.StrictMode><App /></React.StrictMode>);
