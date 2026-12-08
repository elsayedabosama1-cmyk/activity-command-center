import React from 'react';
import { createRoot } from 'react-dom/client';
import { FileRouter } from '@instinct/files';
import { App } from './App';
import './style.css';

// phone mode: real device is small, but layout width may be a shrunk desktop. Rescale so layout width ~400 css px.
const root = document.documentElement;
function applyPhone() {
    const dev = Math.min(screen.width || 9999, screen.height || 9999);
    const w = innerWidth;
    const phone = dev <= 700 || w <= 700;
    (root.style as any).zoom = '';
    if (phone) { const z = innerWidth > 460 ? innerWidth / 400 : 1; if (z > 1.02) (root.style as any).zoom = String(z); }
    root.classList.toggle('ph', phone);
}
applyPhone(); addEventListener('resize', applyPhone);
createRoot(document.getElementById('root')!).render(<FileRouter><App /></FileRouter>);
