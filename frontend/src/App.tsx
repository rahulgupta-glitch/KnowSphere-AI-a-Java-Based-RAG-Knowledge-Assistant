import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useSession } from './auth/SessionContext';
import Layout from './components/Layout';

// Route-level code splitting keeps the first load small and navigation instant afterwards.
const AuthPage = lazy(() => import('./pages/AuthPage'));
const ChatPage = lazy(() => import('./pages/ChatPage'));
const LibraryPage = lazy(() => import('./pages/LibraryPage'));
const AdminPage = lazy(() => import('./pages/AdminPage'));
const HelpPage = lazy(() => import('./pages/HelpPage'));

function Loading() { return <div className="page-loading" role="status" aria-label="Loading"><span className="spinner" /></div>; }

export default function App() {
  const { ready, user } = useSession();
  if (!ready) return <Loading />;
  return (
    <Suspense fallback={<Loading />}>
      <Routes>
        {!user ? (
          <>
            <Route path="/help" element={<HelpPage standalone />} />
            <Route path="*" element={<AuthPage />} />
          </>
        ) : (
          <Route element={<Layout />}>
            <Route index element={<ChatPage />} />
            <Route path="library" element={<LibraryPage />} />
            <Route path="admin" element={user.role === 'ADMIN' ? <AdminPage /> : <Navigate to="/" replace />} />
            <Route path="help" element={<HelpPage />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Route>
        )}
      </Routes>
    </Suspense>
  );
}
