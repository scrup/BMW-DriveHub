import { Toaster } from 'sonner';
import { AuthProvider } from '@/src/app/providers/AuthProvider';
import { QueryProvider } from '@/src/app/providers/QueryProvider';
import { AppRouter } from '@/src/app/router/AppRouter';

export default function App() {
  return (
    <QueryProvider>
      <AuthProvider>
        <AppRouter />
        <Toaster position="top-right" theme="dark" richColors closeButton />
      </AuthProvider>
    </QueryProvider>
  );
}
