import { reactive } from "vue";
import type { FormRules } from "element-plus";
const checkPath = (rule: any, value: string | null, callback: any) => {
  if (value === undefined || value === null || value === "") {
    // 如果值为 undefined 或 null，直接通过验证
    callback();
  } else {
    // 使用正则表达式检查路径
    const regex = /^\/[a-zA-Z0-9]+(?:\/[a-zA-Z0-9]+)*$/;
    if (regex.test(value)) {
      // 路径格式正确，通过验证
      callback();
    } else {
      // 路径格式错误，返回错误信息
      callback(new Error("必须以/开头(拼接字母、数字组成)"));
    }
  }
};

/** 自定义表单规则校验 */
export const formRules = reactive(<FormRules>{
  menuName: [{ required: true, message: "路由名称为必填项", trigger: "blur" }],
  path: [{ validator: checkPath, trigger: "blur" }]
});
