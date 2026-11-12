// Build-time render of the page into dist/index.html (scripts/prerender.mjs): the content is in the
// HTML before any script runs, which helps first paint, search engines and link previews.
import { renderToString } from 'react-dom/server';
import App from './App';

export const render = () => renderToString(<App />);
