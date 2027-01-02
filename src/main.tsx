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

// كل رقم في الواجهة عربي-هندي، سواء رقم من عندنا أو رقم جوه نص جاي من مصدر خارجي
// (عنوان فيديو، خبر، سعر). بيشتغل على نصوص الشجرة بس، وبيتخطى حقول الإدخال.
const AR_DIGITS = '٠١٢٣٤٥٦٧٨٩';
const SKIP = new Set(['INPUT', 'TEXTAREA', 'SCRIPT', 'STYLE']);
function arDigits(node: Node): void {
  if (node.nodeType === 3) {
    const t = node.nodeValue || '';
    if (/[0-9]/.test(t)) node.nodeValue = t.replace(/[0-9]/g, (d) => AR_DIGITS[Number(d)]);
    return;
  }
  if (node.nodeType !== 1) return;
  const el = node as HTMLElement;
  if (SKIP.has(el.tagName) || el.hasAttribute('data-keep-digits')) return;
  for (const child of Array.from(el.childNodes)) arDigits(child);
}
new MutationObserver((muts) => {
  for (const m of muts) {
    if (m.type === 'characterData') arDigits(m.target);
    for (const n of Array.from(m.addedNodes)) arDigits(n);
  }
}).observe(mount, { childList: true, subtree: true, characterData: true });
createRoot(mount).render(<React.StrictMode><App /></React.StrictMode>);
