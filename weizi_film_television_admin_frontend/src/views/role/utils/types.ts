// 虽然字段很少 但是抽离出来 后续有扩展字段需求就很方便了

interface FormItemProps {
  higherRoleIdList: [];
  /** 父级ID */
  parentId: number;
  /** 角色ID */
  roleId: number;
  /** 角色名称 */
  roleName: string;
  /** 角色编号 */
  roleLabel: string;
  /** 状态 */
  status: boolean;
  /** 排序 */
  sort: number;
  /** 备注 */
  remark: string;
}
interface FormProps {
  formInline: FormItemProps;
}

export type { FormItemProps, FormProps };
