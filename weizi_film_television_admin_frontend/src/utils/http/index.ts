import Axios, {
  type AxiosInstance,
  type AxiosRequestConfig,
  type CustomParamsSerializer
} from "axios";
import type {
  PureHttpError,
  RequestMethods,
  PureHttpResponse,
  PureHttpRequestConfig
} from "./types.d";
import { stringify } from "qs";
import NProgress from "../progress";
import { getToken, formatToken } from "@/utils/auth";
import { useAdminStoreHook } from "@/store/modules/admin";

// 相关配置请参考：www.axios-js.com/zh-cn/docs/#axios-request-config-1
const defaultConfig: AxiosRequestConfig = {
  // 请求超时时间
  timeout: 10000,
  headers: {
    Accept: "application/json, text/plain, */*",
    "Content-Type": "application/json",
    "X-Requested-With": "XMLHttpRequest"
  },
  // 数组格式参数序列化（https://github.com/axios/axios/issues/5142）
  paramsSerializer: {
    serialize: stringify as unknown as CustomParamsSerializer
  }
};

function decodeMojibakeMessage(msg: unknown): string {
  if (typeof msg !== "string" || !msg) return "";
  // Typical mojibake sample: è¯·é‡æ–°ç™»å½•ï¼
  if (!/[ÃÂ]|[èéæï]/.test(msg)) return msg;
  try {
    const bytes = Uint8Array.from(
      msg.split("").map(ch => ch.charCodeAt(0) & 0xff)
    );
    const decoded = new TextDecoder("utf-8").decode(bytes);
    return decoded || msg;
  } catch {
    return msg;
  }
}

function normalizeResponseMessage(data: any) {
  if (!data || typeof data !== "object") return;
  if (typeof data.msg === "string") {
    data.msg = decodeMojibakeMessage(data.msg);
  }
  if (typeof data.message === "string") {
    data.message = decodeMojibakeMessage(data.message);
  }
}

class PureHttp {
  constructor() {
    this.httpInterceptorsRequest();
    this.httpInterceptorsResponse();
  }

  /** token过期后，暂存待执行的请求 */
  private static requests = [];

  /** 初始化配置对象 */
  private static initConfig: PureHttpRequestConfig = {};

  /** 保存当前Axios实例对象 */
  private static axiosInstance: AxiosInstance = Axios.create(defaultConfig);

  /** 重连原始请求 */
  private static retryOriginalRequest(config: PureHttpRequestConfig) {
    return new Promise(resolve => {
      PureHttp.requests.push((token: string) => {
        config.headers["Weizi-Authorization"] = formatToken(token);
        resolve(config);
      });
    });
  }

  /** 请求拦截 */
  private httpInterceptorsRequest(): void {
    PureHttp.axiosInstance.interceptors.request.use(
      async (config: PureHttpRequestConfig): Promise<any> => {
        // 开启进度条动画
        NProgress.start();

        // FormData 不能带 application/json，否则后端会认为不是 multipart 请求
        if (config.data instanceof FormData) {
          if (config.headers) {
            delete config.headers["Content-Type"];
          }
        }

        // 优先判断post/get等方法是否传入回调，否则执行初始化设置等回调
        if (typeof config.beforeRequestCallback === "function") {
          config.beforeRequestCallback(config);
          return config;
        }
        if (PureHttp.initConfig.beforeRequestCallback) {
          PureHttp.initConfig.beforeRequestCallback(config);
          return config;
        }
        /** 请求白名单，放置一些不需要token的接口（通过设置请求白名单，防止token过期后再请求造成的死循环问题） */
        const whiteList = ["/login"];
        if (!whiteList.find(url => url === config.url)) {
          const data = getToken();
          if (data) {
            config.headers["Weizi-Authorization"] = formatToken(data.token);
          }
        }
        return config;
      },
      error => {
        return Promise.reject(error);
      }
    );
  }

  /** 响应拦截 */
  private httpInterceptorsResponse(): void {
    const instance = PureHttp.axiosInstance;
    instance.interceptors.response.use(
      (response: PureHttpResponse) => {
        const $config = response.config;
        // 关闭进度条动画
        NProgress.done();

        normalizeResponseMessage(response.data);

        // 检查后端返回的 code 字段是否为 403
        if (response.data.code === 403) {
          const reqUrl = $config?.url || "";
          const msg = response.data.msg || "Unauthorized";
          // 登录接口403属于账号或密码错误，不触发登出重定向
          if (reqUrl.includes("/admin/auth/login") || reqUrl.includes("auth/login")) {
            return Promise.reject(new Error("您输入的账号或密码错误"));
          }
          useAdminStoreHook().logOut();
          return Promise.reject(new Error(msg));
        }
        // 优先判断post/get等方法是否传入回调，否则执行初始化设置等回调
        if (typeof $config.beforeResponseCallback === "function") {
          $config.beforeResponseCallback(response);
          return response.data;
        }
        if (PureHttp.initConfig.beforeResponseCallback) {
          PureHttp.initConfig.beforeResponseCallback(response);
          return response.data;
        }
        return response.data;
      },
      (error: PureHttpError) => {
        const $error = error;
        $error.isCancelRequest = Axios.isCancel($error);
        // 关闭进度条动画
        NProgress.done();

        // HTTP 403 会走 error 分支，这里要统一处理登录失效
        const status = $error?.response?.status;
        if (status === 403) {
          normalizeResponseMessage($error.response?.data);
          const reqUrl = $error?.config?.url || "";
          if (reqUrl.includes("/admin/auth/login") || reqUrl.includes("auth/login")) {
            return Promise.reject(new Error("您输入的账号或密码错误"));
          }
          const msg =
            $error?.response?.data?.msg ||
            $error?.response?.data?.message ||
            "请重新登录！";
          useAdminStoreHook().logOut();
          return Promise.reject(new Error(msg));
        }

        // 所有的响应异常 区分来源为取消请求/非取消请求
        return Promise.reject($error);
      }
    );
  }

  /** 通用请求工具函数 */
  public request<T>(
    method: RequestMethods,
    url: string,
    param?: AxiosRequestConfig,
    axiosConfig?: PureHttpRequestConfig
  ): Promise<T> {
    const config = {
      method,
      url,
      ...param,
      ...axiosConfig
    } as PureHttpRequestConfig;

    // 单独处理自定义请求/响应回调
    return new Promise((resolve, reject) => {
      PureHttp.axiosInstance
        .request(config)
        .then((response: undefined) => {
          resolve(response);
        })
        .catch(error => {
          reject(error);
        });
    });
  }

  /** 单独抽离的post工具函数 */
  public post<T, P>(
    url: string,
    params?: AxiosRequestConfig<T>,
    config?: PureHttpRequestConfig
  ): Promise<P> {
    return this.request<P>("post", url, params, config);
  }

  /** 单独抽离的get工具函数 */
  public get<T, P>(
    url: string,
    params?: AxiosRequestConfig<T>,
    config?: PureHttpRequestConfig
  ): Promise<P> {
    return this.request<P>("get", url, params, config);
  }
}

export const http = new PureHttp();
