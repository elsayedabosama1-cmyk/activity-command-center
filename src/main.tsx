import React from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import './design-system.css';
import './style.css';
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
