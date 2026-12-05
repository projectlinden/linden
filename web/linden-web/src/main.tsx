import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import './styles/base.css';
import { App } from './App';

const rootElement = document.getElementById('root');
if (rootElement === null) {
  throw new Error('index.html has no element with id "root" – the app has nowhere to render.');
}

createRoot(rootElement).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
