import editForm from "../form.vue";
import { message } from "@/utils/message";
import {
  deleteRole,
  getRoleList,
  saveRole,
  updateRole,
  getRoleParentIdList
} from "@/api/role";
import { addDialog } from "@/components/ReDialog";
import { OperationType } from "@/utils/enum";
import type { FormItemProps } from "../utils/types";
import type { PaginationProps } from "@pureadmin/table";
import { reactive, ref, onMounted, h, toRaw } from "vue";
import { $t, transformI18n } from "@/plugins/i18n";
import { useRoleStoreHook } from "../../../store/modules/role";

export function useRole() {
  const form = reactive({
    roleName: "",
    roleLabel: "",
    currentPage: 1,
    pageSize: 10
  });
  const formRef = ref();
  const dataList = ref([]);
  const loading = ref(true);
  const pagination = reactive<PaginationProps>({
    total: 0,
    pageSize: 10,
    currentPage: 1,
    background: true
  });

  const getStatusType = (
    isAvailable: boolean,
    text = false
  ): string | "danger" | "success" => {
    if (isAvailable) {
      return text ? "禁用" : "danger";
    }
    return text ? "启用" : "success";
  };

  const columns: TableColumnList = [
    {
      label: "module.roleManagement.roleName",
      prop: "roleName", // 修改这里
      minWidth: 120
    },
    {
      label: "module.roleManagement.roleLabel",
      prop: "roleLabel", // 修改这里
      minWidth: 150
    },
    {
      label: "module.roleManagement.status",
      minWidth: 130,
      cellRenderer: ({ row, props }) => (
        <el-tag
          size={
            ((props?.size as string) || "default") as
              | "large"
              | "default"
              | "small"
          }
          type={getStatusType(row.status) as "danger" | "success"}
          effect="plain"
        >
          {getStatusType(row.status, true)}
        </el-tag>
      )
    },
    {
      label: "module.roleManagement.remark",
      prop: "remark",
      minWidth: 150
    },
    {
      label: "module.roleManagement.createTime",
      prop: "createTime",
      minWidth: 180
    },
    {
      label: "buttons.hsoperation",
      fixed: "right",
      width: 240,
      slot: "operation"
    }
  ];

  function handleDelete(row) {
    deleteRole(row.roleId)
      .then(res => {
        console.log("res: ", res);
        if (res.code === 200) {
          let messageContent = $t(
            "module.roleManagement.deleteSuccessMessage",
            {
              roleName: transformI18n(row.roleName)
            }
          );
          message(messageContent, {
            type: "success"
          });
        } else {
          console.log("res.msg: ", res.msg);
          message(res.msg, { type: "error" });
        }
      })
      .finally(() => {
        onSearch();
      });
  }

  function handleSizeChange(val: number) {
    form.pageSize = val;
    console.log(`${val} items per page`);
  }

  function handleCurrentChange(val: number) {
    form.currentPage = val;
    console.log(`current page: ${val}`);
  }

  function handleSelectionChange(val) {
    console.log("handleSelectionChange", val);
  }

  async function onSearch() {
    loading.value = true;
    const { data } = await getRoleList(toRaw(form));
    dataList.value = data?.list || [];
    pagination.total = data?.total || 0;

    setTimeout(() => {
      loading.value = false;
    }, 500);
  }

  const resetForm = formEl => {
    if (!formEl) return;
    formEl.resetFields();
    onSearch();
  };

  function openDialog(addOrEdit = OperationType.ADD, row?: FormItemProps) {
    useRoleStoreHook().SET_IS_FIRST(true);
    let title = "module.roleManagement.dialogAddTitle";
    let parentIds = [];
    if (addOrEdit !== OperationType.ADD) {
      title = "module.roleManagement.dialogEditTitle";
      useRoleStoreHook().SET_IS_EDIT(addOrEdit === OperationType.EDIT);
      getRoleParentIdList({ roleId: row?.roleId }).then(({ data, code }) => {
        if (code === 200 || data) {
          useRoleStoreHook().SET_EDIT_ROLE_ID_LIST(data);
        }
      });
    }
    addDialog({
      title: transformI18n(title),
      props: {
        formInline: {
          parentId: parentIds,
          roleId: row?.roleId,
          roleName: row?.roleName ?? "",
          roleLabel: row?.roleLabel ?? "",
          status: row?.status ?? false,
          sort: row?.sort ?? 0,
          remark: row?.remark ?? ""
        }
      },
      width: "40%",
      draggable: true,
      fullscreenIcon: true,
      closeOnClickModal: false,
      contentRenderer: () => h(editForm, { ref: formRef }),
      beforeSure: (done, { options }) => {
        const FormRef = formRef.value.getRef();
        const curData = options.props.formInline as FormItemProps;
        function chores() {
          let messageContent = $t("module.roleManagement.saveSuccessMessage", {
            addOrEdit: transformI18n(title),
            roleName: curData.roleName
          });
          message(messageContent, {
            type: "success"
          });
          useRoleStoreHook().SET_IS_FIRST(true);
          done(); // 关闭弹框
          onSearch(); // 刷新表格数据
        }
        FormRef.validate(valid => {
          if (valid) {
            // 表单规则校验通过
            if (addOrEdit === OperationType.ADD) {
              saveRole(curData).then(res => {
                if (res.code === 200 || res.code === 403) {
                  chores();
                } else {
                  message(res.msg, { type: "error" });
                }
              });
            } else {
              updateRole(curData).then(res => {
                if (res.code === 200 || res.code === 403) {
                  chores();
                } else {
                  message(res.msg, { type: "error" });
                }
              });
            }
          }
        });
      }
    });
  }

  /** 菜单权限 */
  function handleMenu() {
    message("等菜单管理页面开发后完善");
  }

  /** 数据权限 可自行开发 */
  // function handleDatabase() {}

  onMounted(() => {
    onSearch();
  });

  return {
    form,
    loading,
    columns,
    dataList,
    pagination,
    onSearch,
    resetForm,
    openDialog,
    handleMenu,
    handleDelete,
    handleSizeChange,
    handleCurrentChange,
    handleSelectionChange
  };
}
