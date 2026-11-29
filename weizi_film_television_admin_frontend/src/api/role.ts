import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type Result<T = any> = {
  code: number;
  data?: T;
  msg?: string;
};

type RolePageData = {
  list: Array<any>;
  total: number;
};

/** 获取角色管理列表 */
export const getRoleList = (params?: object) => {
  return http.request<Result<RolePageData>>(
    "get",
    baseAdminUrlApi("role/list"),
    {
      params
    }
  );
};

/** 获取角色父级ID列表 */
export const getRoleParentIdList = (params?: object) => {
  return http.request<Result<number[]>>(
    "get",
    baseAdminUrlApi("role/getRoleParentIdList"),
    { params }
  );
};

/** 获取角色子列表 */
export const getRoleChildrenList = (params?: object) => {
  return http.request<Result<Array<any>>>(
    "get",
    baseAdminUrlApi("role/getRoleChildrenList"),
    { params }
  );
};

/** 新增角色 */
export const saveRole = (data?: object) => {
  return http.request<Result>("post", baseAdminUrlApi("role/save"), { data });
};

/** 更新角色 */
export const updateRole = (data?: object) => {
  return http.request<Result>("post", baseAdminUrlApi("role/update"), { data });
};

/** 删除角色 */
export const deleteRole = (roleId?: number) => {
  let params = {
    roleId: roleId
  };
  return http.request<Result>("get", baseAdminUrlApi("role/delete"), {
    params
  });
};
