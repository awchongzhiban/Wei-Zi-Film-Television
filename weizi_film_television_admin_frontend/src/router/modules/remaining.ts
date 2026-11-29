import { $t } from "@/plugins/i18n";
const Layout = () => import("@/layout/index.vue");

export default [
  {
    path: "/login",
    name: "Login",
    component: () => import("@/views/login/index.vue"),
    meta: {
      title: $t("menus.hslogin"),
      showLink: false,
      rank: 101
    }
  },
  {
    path: "/error/404",
    name: "404",
    component: () => import("@/views/error/404.vue"),
    meta: {
      title: $t("menus.hsfourZeroFour"),
      showLink: false,
      rank: 104
    }
  },
  {
    path: "/500",
    name: "500",
    component: () => import("@/views/error/500.vue"),
    meta: {
      title: $t("menus.hsFive"),
      showLink: false,
      rank: 105
    }
  },
  {
    path: "/redirect",
    component: Layout,
    meta: {
      title: $t("status.hsLoad"),
      showLink: false,
      rank: 102
    },
    children: [
      {
        path: "/redirect/:path(.*)",
        name: "Redirect",
        component: () => import("@/layout/redirect.vue")
      }
    ]
  },
  {
    path: "/media/upload-task",
    name: "UploadTask",
    component: Layout,
    meta: {
      title: "上传任务总览",
      showLink: false,
      rank: 106
    },
    children: [
      {
        path: "",
        name: "UploadTaskIndex",
        component: () => import("@/views/media/upload-task/index.vue"),
        meta: {
          title: "上传任务总览",
          showLink: false
        }
      }
    ]
  },
  {
    path: "/media/danmaku",
    name: "DanmakuManage",
    component: Layout,
    meta: {
      title: "弹幕管理",
      showLink: true,
      icon: "chatDotSquare",
      ranks: 107
    },
    children: [
      {
        path: "",
        name: "DanmakuManageIndex",
        component: () => import("@/views/media/danmaku/index.vue"),
        meta: {
          title: "弹幕管理",
          showLink: true
        }
      }
    ]
  },
  {
    path: "/media/review-history",
    name: "ReviewHistory",
    component: Layout,
    meta: {
      title: "审核历史",
      showLink: true,
      icon: "histogram",
      ranks: 108
    },
    children: [
      {
        path: "",
        name: "ReviewHistoryIndex",
        component: () => import("@/views/media/review/history.vue"),
        meta: {
          title: "审核历史",
          showLink: true
        }
      }
    ]
  },
  {
    path: "/media/movie/editor",
    name: "MovieEditor",
    component: Layout,
    meta: {
      title: "电影编辑",
      showLink: false,
      rank: 107
    },
    children: [
      {
        path: "",
        name: "MovieEditorIndex",
        component: () => import("@/views/media/movie/editor.vue"),
        meta: {
          title: "电影编辑",
          showLink: false
        }
      }
    ]
  },
  {
    path: "/media/series/editor",
    name: "SeriesEditor",
    component: Layout,
    meta: {
      title: "电视剧编辑",
      showLink: false,
      rank: 108
    },
    children: [
      {
        path: "",
        name: "SeriesEditorIndex",
        component: () => import("@/views/media/series/editor.vue"),
        meta: {
          title: "电视剧编辑",
          showLink: false
        }
      }
    ]
  },
  // 下面是一个无layout菜单的例子（一个全屏空白页面），因为这种情况极少发生，所以只需要在前端配置即可（配置路径：src/router/modules/remaining.ts）
  {
    path: "/empty",
    name: "Empty",
    component: () => import("@/views/404/index.vue"),
    meta: {
      title: $t("menus.hsempty"),
      showLink: false,
      rank: 103
    }
  }
] satisfies Array<RouteConfigsTable>;
