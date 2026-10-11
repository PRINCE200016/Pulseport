import { RouterProvider } from 'react-router-dom';
import { AppProviders } from './app/providers';
import { AppBootstrap } from './app/AppBootstrap';
import { router } from './app/router';
import { setNavigator } from './app/navigation';

// The API client navigates through the router, so the in-memory session survives redirects
setNavigator((to, options) => void router.navigate(to, options));

export const App = () => (
  <AppProviders>
    <AppBootstrap>
      <RouterProvider router={router} />
    </AppBootstrap>
  </AppProviders>
);
