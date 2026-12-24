import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { ApiError } from './api/client'
import App from './App.tsx'
import { AuthProvider } from './auth/AuthContext'
import '@fontsource-variable/nunito-sans'
import './index.css'
import { applyTheme, storedTheme } from './theme'
import { applyLanguage } from './i18n'

// Before the first paint, so a dark pick does not flash light.
applyTheme(storedTheme())
applyLanguage()

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Client errors (400, 401, 403, 404) will not change on retry; server or network errors might.
      retry: (count, error) => !(error instanceof ApiError && error.status >= 400 && error.status < 500) && count < 2,
      refetchOnWindowFocus: false,
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AuthProvider>
          <App />
        </AuthProvider>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
)
