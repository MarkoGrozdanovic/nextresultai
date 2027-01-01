import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import '@fontsource-variable/inter';
import { App } from './App';
import { finishSilentCallback, isSilentCallback, startAuth } from './auth';
import './index.css';

async function start() {
  const root = document.getElementById('root');
  if (!root) {
    throw new Error('index.html has no element with the id "root"');
  }
  const pageState = await startAuth();
  createRoot(root).render(
    <StrictMode>
      <App initial={pageState} />
    </StrictMode>,
  );
}

void (isSilentCallback() ? finishSilentCallback() : start());
