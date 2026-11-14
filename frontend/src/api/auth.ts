import { api, clearToken, clearUser, getToken, getUser, setToken, setUser } from './client';
import type { LoginUser } from './types';

/**
 * 认证 API 与本地会话管理。
 */
export const login = async (username: string, password: string): Promise<LoginUser> => {
  const user = await api.post<LoginUser>('/auth/login', { username, password });
  setToken(user.token);
  setUser(user);
  return user;
};

export const logout = () => {
  if (getToken()) {
    api.post('/auth/logout').catch(() => undefined);
  }
  clearToken();
  clearUser();
};

export const currentUser = (): LoginUser | null => getUser();
