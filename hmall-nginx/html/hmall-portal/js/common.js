// 设置后台服务地址
axios.defaults.baseURL = "/api";
axios.defaults.timeout = 2000;
// request拦截器
axios.interceptors.request.use(
  config => {
    const token = sessionStorage.getItem("token")
    if (token) {
      config.headers['authorization'] = 'Bearer ' + token
    }
    return config
  }
)

// 不带拦截器的原始实例：用于刷新/注销，避免带上过期 Authorization 或触发 401 递归
const rawAxios = axios.create({
  baseURL: "/api",
  timeout: 5000
});

function clearSession() {
  sessionStorage.removeItem("user-info")
  sessionStorage.removeItem("token")
}

// single-flight：并发 401 时共享同一次刷新请求（refresh token 一次一换）
let refreshPromise = null;
function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = rawAxios.post("/users/refresh")
      .then(resp => {
        const data = resp && resp.data ? resp.data : {};
        if (!data.token) {
          throw new Error("刷新令牌失败");
        }
        const { token, ...rest } = data;
        const oldUser = util.store.get("user-info") || {};
        sessionStorage.setItem("token", token);
        util.store.set("user-info", Object.assign({}, oldUser, rest));
        return token;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

// 响应拦截器
axios.interceptors.response.use(
  response => response.data,
  err => {
    const cfg = err.config || {};
    const status = err.response ? err.response.status : 0;
    const url = cfg.url || "";
    const skipAutoRefresh = url.indexOf("/users/refresh") >= 0 || url.indexOf("/users/login") >= 0;

    // access token 过期：静默刷新一次并重放原请求
    if (status === 401 && !cfg.__retried && !skipAutoRefresh) {
      cfg.__retried = true;
      return refreshAccessToken()
        .then(token => {
          cfg.headers = cfg.headers || {};
          cfg.headers['authorization'] = 'Bearer ' + token;
          return axios(cfg);
        })
        .catch(() => {
          clearSession();
          location.href = "/login.html";
          return Promise.reject(err);
        });
    }

    // 认证失败且无法自动恢复，需要重新登录
    if (status === 401 && !skipAutoRefresh) {
      clearSession();
      location.href = "/login.html";
    }
    return Promise.reject(err);
  }
)

const util = {
  isLogin(){
    return !!sessionStorage.getItem("user-info");
  },
  logout(){
    const token = sessionStorage.getItem("token");
    const headers = token ? { authorization: 'Bearer ' + token } : {};
    rawAxios.post("/users/logout", null, { headers })
      .catch(() => {})
      .then(() => {
        clearSession();
        location.reload();
      });
  },
  getUrlParam(name) {
    let reg = new RegExp("(^|&)" + name + "=([^&]*)(&|$)", "i");
    let r = window.location.search.substr(1).match(reg);
    if (r != null) {
      return decodeURI(r[2]);
    }
    return "";
  },
  formatPrice(val) {
    // 价格转为整数
    if (typeof val === 'string') {
      if (isNaN(val)) {
        return null;
      }
      const index = val.lastIndexOf(".");
      let p = "";
      if (index < 0) {
        // 无小数
        p = val + "00";
      } else if (index === p.length - 2) {
        // 1位小数
        p = val.replace("\.", "") + "0";
      } else {
        // 2位小数
        p = val.replace("\.", "")
      }
      return parseInt(p);
    } else if (typeof val === 'number') {
      if (val == null) {
        return null;
      }
      const s = val + '';
      if (s.length === 0) {
        return "0.00";
      }
      if (s.length === 1) {
        return "0.0" + val;
      }
      if (s.length === 2) {
        return "0." + val;
      }
      const i = s.indexOf(".");
      if (i < 0) {
        return s.substring(0, s.length - 2) + "." + s.substring(s.length - 2)
      }
      const num = s.substring(0, i) + s.substring(i + 1);
      if (i === 1) {
        // 1位整数
        return "0.0" + num;
      }
      if (i === 2) {
        return "0." + num;
      }
      if (i > 2) {
        return num.substring(0, i - 2) + "." + num.substring(i - 2)
      }
    }
  },
  store: {
    set(key, obj) {
      sessionStorage.setItem(key, JSON.stringify(obj))
    },
    get(key) {
      return JSON.parse(sessionStorage.getItem(key))
    },
    del(key) {
      sessionStorage.removeItem(key)
    }
  }
}
