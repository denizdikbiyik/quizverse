import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { AuthProvider } from 'react-oidc-context';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ConfigProvider, App as AntApp } from 'antd';
import trTR from 'antd/locale/tr_TR';
import { App } from './App';

const issuer = import.meta.env.VITE_AUTH_ISSUER ?? 'http://localhost:8180/realms/quizverse';

const oidc = {
  authority: issuer,
  client_id: 'admin-panel',
  redirect_uri: `${window.location.origin}/`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  scope: 'openid profile email',
  automaticSilentRenew: true,
  // remove ?code=&state= from the URL after login
  onSigninCallback: () => window.history.replaceState({}, document.title, window.location.pathname),
};

const queryClient = new QueryClient({ defaultOptions: { queries: { staleTime: 15_000, retry: 1 } } });

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <AuthProvider {...oidc}>
      <QueryClientProvider client={queryClient}>
        <ConfigProvider locale={trTR} theme={{ token: { colorPrimary: '#5B4BFF', borderRadius: 10 } }}>
          <AntApp>
            <BrowserRouter>
              <App />
            </BrowserRouter>
          </AntApp>
        </ConfigProvider>
      </QueryClientProvider>
    </AuthProvider>
  </React.StrictMode>,
);
