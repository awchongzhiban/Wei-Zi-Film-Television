<script setup lang="ts">
import { ref } from "vue";
import type { CascaderProps } from "element-plus";
import { formRules } from "./utils/rule";
import { FormProps } from "./utils/types";
import { usePublicSwitchHooks } from "@/utils/switchHooks";
import { getRoleChildrenList } from "@/api/role";
import { useRoleStoreHook } from "../../store/modules/role";

const props = withDefaults(defineProps<FormProps>(), {
  formInline: () => ({
    higherRoleIdList: [],
    parentId: null,
    roleId: null,
    roleName: "",
    roleLabel: "",
    status: true,
    sort: 0,
    remark: ""
  })
});

const ruleFormRef = ref();
const newFormInline = ref(props.formInline);
const isEdit = ref(useRoleStoreHook().isEdit);
const editRoleIdList = ref(useRoleStoreHook().editRoleIdList);
const { switchStyle } = usePublicSwitchHooks();

function getRef() {
  return ruleFormRef.value;
}

const roleProps: CascaderProps = {
  value: "roleId",
  label: "roleName",
  emitPath: false,
  checkStrictly: true,
  lazy: true,
  lazyLoad(node, resolve) {
    let params = null;
    if (useRoleStoreHook().isFirst) {
      getRoleChildrenList()
        .then(({ data }) => {
          resolve(data);
        })
        .catch(error => {
          console.error("Error loading children:", error);
          resolve([]);
        })
        .finally(() => {
          useRoleStoreHook().SET_IS_FIRST(false);
        });
      console.log("useRoleStoreHook().isEdit: ", isEdit.value);
      console.log("useRoleStoreHook().editRoleIdList: ", editRoleIdList.value);
      console.log(
        "editRoleIdList.length > 0: ",
        editRoleIdList.value.length > 0
      );
      console.log(
        "isEdit && editRoleIdList.length > 0: ",
        isEdit.value && editRoleIdList.value.length > 0
      );
      if (isEdit.value && editRoleIdList.value.length > 0) {
        console.log("editRoleIdList: ", editRoleIdList.value);
      }
      return;
    }
    if (node.data.roleId) {
      params = {
        roleId: node.data.roleId
      };
    }
    getRoleChildrenList(params)
      .then(({ data }) => {
        resolve(data);
      })
      .catch(error => {
        console.error("Error loading children:", error);
        resolve([]);
      });
  }
};
defineExpose({ getRef });
</script>

<template>
  <el-form
    ref="ruleFormRef"
    :model="newFormInline"
    :rules="formRules"
    label-width="115px"
  >
    <el-form-item
      :label="$t('module.roleManagement.previousRole')"
      prop="parentId"
    >
      <el-cascader
        v-model="newFormInline.parentId"
        :props="roleProps"
        clearable
        filterable
      />
    </el-form-item>
    <el-form-item
      :label="$t('module.roleManagement.roleLabel')"
      prop="roleLabel"
    >
      <el-input
        v-model="newFormInline.roleLabel"
        clearable
        :placeholder="$t('module.roleManagement.roleLabelPlaceholder')"
      />
    </el-form-item>
    <el-form-item :label="$t('module.roleManagement.roleName')" prop="roleName">
      <el-input
        v-model="newFormInline.roleName"
        clearable
        :placeholder="$t('module.roleManagement.roleNamePlaceholder')"
      />
    </el-form-item>
    <el-form-item :label="$t('module.roleManagement.status')" prop="status">
      <el-switch
        v-model="newFormInline.status"
        :active-value="false"
        :inactive-value="true"
        :active-text="$t('type.status.enable')"
        :inactive-text="$t('type.status.disable')"
        inline-prompt
        :style="switchStyle"
      />
    </el-form-item>
    <el-form-item :label="$t('module.roleManagement.sort')" prop="sort">
      <el-input-number
        v-model="newFormInline.sort"
        :min="0"
        :max="999999"
        controls-position="right"
      />
    </el-form-item>
    <el-form-item :label="$t('module.roleManagement.remark')">
      <el-input
        v-model="newFormInline.remark"
        :placeholder="$t('module.roleManagement.remarkPlaceholder')"
        type="textarea"
        maxlength="1000"
        show-word-limit
      />
    </el-form-item>
  </el-form>
</template>
