import axios, { AxiosError } from 'axios';
import type { LoginUser } from './types';

const TOKEN_KEY = 'hospital_token';
const USER_KEY = 'hospital_user';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY);
}

export function getUser(): LoginUser | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as LoginUser) : null;
  } catch {
    return null;
  }
}

export function setUser(user: LoginUser) {
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearUser() {
  localStorage.removeItem(USER_KEY);
}

const instance = axios.create({
  baseURL: '/api',
  timeout: 10000,
});

// 请求拦截：附带认证令牌
instance.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers['X-Auth-Token'] = token;
  }
  return config;
});

// 统一解包：后端响应 { code, message, data }，成功返回 data，失败抛错
instance.interceptors.response.use(
  (res) => {
    const body = res.data;
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data;
      }
      if (body.code === 401) {
        clearToken();
        clearUser();
        if (!window.location.pathname.startsWith('/login')) {
          window.location.href = '/login';
        }
      }
      return Promise.reject(new Error(body.message || '请求失败'));
    }
    return body;
  },
  (err: AxiosError<{ message?: string }>) => {
    if (err.response?.status === 401) {
      clearToken();
      clearUser();
      if (!window.location.pathname.startsWith('/login')) {
        window.location.href = '/login';
      }
    }
    const msg = err.response?.data?.message || err.message || '网络异常';
    return Promise.reject(new Error(msg));
  },
);

export const api = {
  get: <T>(url: string, params?: Record<string, unknown>) =>
    instance.get<T, T>(url, { params }),
  post: <T>(url: string, data?: unknown) => instance.post<T, T>(url, data),
  put: <T>(url: string, data?: unknown, params?: Record<string, unknown>) =>
    instance.put<T, T>(url, data, { params }),
};
