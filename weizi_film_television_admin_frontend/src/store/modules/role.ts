import { defineStore } from "pinia";
import { store } from "@/store";

type RoleState = {
  isFirst: boolean;
  isEdit: boolean;
  editRoleIdList: number[];
};

export const useRoleStore = defineStore({
  id: "weizi-role",
  state: (): RoleState => ({
    isFirst: true,
    isEdit: false,
    editRoleIdList: []
  }),
  actions: {
    SET_IS_FIRST(value: boolean) {
      this.isFirst = value;
    },
    SET_IS_EDIT(value: boolean) {
      this.isEdit = value;
    },
    SET_EDIT_ROLE_ID_LIST(value: number[]) {
      this.editRoleIdList = Array.isArray(value) ? value : [];
    }
  }
});

export function useRoleStoreHook() {
  return useRoleStore(store);
}
