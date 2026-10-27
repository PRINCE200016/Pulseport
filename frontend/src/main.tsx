import React from 'react';
import ReactDOM from 'react-dom/client';
import { App } from './App';
import './index.css';
// Captures the PWA install prompt from the first page load (it fires only once per visit)
import './features/member/install';
import { registerServiceWorker } from './pwa/register';

registerServiceWorker();

ReactDOM.createRoot(document.getElementById('root') as HTMLElement).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
