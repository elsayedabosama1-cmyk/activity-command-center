import React from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import './style.css';
const root = document.documentElement;
function applyPhone() {
  const dev = Math.min(screen.width || 9999, screen.height || 9999);
  const phone = dev <= 700 || innerWidth <= 700;
  (root.style as any).zoom = '';
  if (phone) { const z = innerWidth > 460 ? innerWidth / 400 : 1; if (z > 1.02) (root.style as any).zoom = String(z); }
  root.classList.toggle('ph', phone);
}
applyPhone();
addEventListener('resize', applyPhone);
const mount = document.getElementById('root');
if (!mount) throw new Error('Missing #root mount element');
createRoot(mount).render(<React.StrictMode><App /></React.StrictMode>);
