import { QueryClient } from '@tanstack/react-query';
import { toApiError } from '../api/errors';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Retry only what a second try can fix: network failures and server errors, once.
      // 4xx answers are final; 429 is retried by the API client using Retry-After.
      retry: (failureCount, error) => {
        const status = toApiError(error).status;
        return failureCount < 1 && (status === undefined || status >= 500);
      },
      refetchOnWindowFocus: false,
      staleTime: 1000 * 60 * 2,
    },
  },
});
