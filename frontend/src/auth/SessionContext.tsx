import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, hasToken, onUnauthorized, setToken } from '../services/api';
import type { Space, UserProfile } from '../services/types';

interface SessionState {
  ready: boolean;
  user: UserProfile | null;
  spaces: Space[];
  space: Space | null;
  setSpaceId: (id: string) => void;
  refreshSpaces: () => Promise<Space[]>;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, name: string, password: string) => Promise<void>;
  logout: () => void;
}

const Ctx = createContext<SessionState | null>(null);
export function useSession(): SessionState {
  const v = useContext(Ctx);
  if (!v) throw new Error('useSession must be used inside SessionProvider');
  return v;
}

const SPACE_KEY = 'ks_space';

export function SessionProvider({ children }: { children: ReactNode }) {
  const [ready, setReady] = useState(false);
  const [user, setUser] = useState<UserProfile | null>(null);
  const [spaces, setSpaces] = useState<Space[]>([]);
  const [spaceId, setSpaceIdState] = useState<string | null>(() => {
    try { return sessionStorage.getItem(SPACE_KEY); } catch { return null; }
  });

  const setSpaceId = useCallback((id: string) => {
    setSpaceIdState(id);
    try { sessionStorage.setItem(SPACE_KEY, id); } catch { /* ignore */ }
  }, []);

  const refreshSpaces = useCallback(async () => {
    const list = await api.spaces();
    setSpaces(list);
    setSpaceIdState((cur) => (cur && list.some((s) => s.id === cur) ? cur : list[0]?.id ?? null));
    return list;
  }, []);

  const logout = useCallback(() => {
    setToken(null);
    setUser(null);
    setSpaces([]);
    try { sessionStorage.removeItem(SPACE_KEY); } catch { /* ignore */ }
  }, []);

  useEffect(() => { onUnauthorized(() => { setUser(null); setSpaces([]); }); }, []);

  // Restore a session after a page refresh.
  useEffect(() => {
    const ctrl = new AbortController();
    (async () => {
      if (hasToken()) {
        try {
          setUser(await api.me(ctrl.signal));
          await refreshSpaces();
        } catch { /* token invalid: api layer already cleared it */ }
      }
      if (!ctrl.signal.aborted) setReady(true);
    })();
    return () => ctrl.abort();
  }, [refreshSpaces]);

  const start = useCallback(async (res: { token: string; user: UserProfile }) => {
    setToken(res.token);
    setUser(res.user);
    await refreshSpaces();
  }, [refreshSpaces]);

  const login = useCallback(async (email: string, password: string) => { await start(await api.login(email, password)); }, [start]);
  const register = useCallback(async (email: string, name: string, password: string) => {
    await start(await api.register(email, name, password));
  }, [start]);

  const space = useMemo(() => spaces.find((s) => s.id === spaceId) ?? null, [spaces, spaceId]);
  const value = useMemo<SessionState>(
    () => ({ ready, user, spaces, space, setSpaceId, refreshSpaces, login, register, logout }),
    [ready, user, spaces, space, setSpaceId, refreshSpaces, login, register, logout],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}
