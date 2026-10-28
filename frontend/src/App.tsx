import { RouterProvider } from 'react-router-dom';
import { AppProviders } from './app/providers';
import { AppBootstrap } from './app/AppBootstrap';
import { router } from './app/router';
import { setNavigator } from './app/navigation';
import { useAndroidBackButton } from './native/backButton';
import { PushBridge } from './push/push';

// The API client navigates through the router, so the in-memory session survives redirects
setNavigator((to, options) => void router.navigate(to, options));

/** Android back button inside the app (D63); renders nothing. */
const AndroidBack = () => {
  useAndroidBackButton();
  return null;
};

export const App = () => (
  <AppProviders>
    <AndroidBack />
    <PushBridge />
    <AppBootstrap>
      <RouterProvider router={router} />
    </AppBootstrap>
  </AppProviders>
);
