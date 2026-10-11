import type { RouteObject } from 'react-router-dom';
import { ScreenPlaceholder } from './ScreenPlaceholder';

/** Routes of the navigation map whose screens a later milestone builds. */
export const planned = (milestone: 'F2' | 'F3' | 'F4', paths: string[]): RouteObject[] =>
  paths.map((path) =>
    path === ''
      ? { index: true, element: <ScreenPlaceholder milestone={milestone} /> }
      : { path, element: <ScreenPlaceholder milestone={milestone} /> },
  );
