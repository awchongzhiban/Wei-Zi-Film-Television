<template>
  <div>
    <el-card shadow="never">
      <el-form :inline="true" @submit.prevent>
        <el-form-item label="类型">
          <el-select
            v-model="typeFilter"
            clearable
            placeholder="全部"
            style="width: 140px"
            @change="loadTree"
          >
            <el-option label="类型" value="GENRE" />
            <el-option label="标签" value="TAG" />
            <el-option label="主题" value="THEME" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="openDialog(null)">
            新增一级分类
          </el-button>
        </el-form-item>
      </el-form>

      <el-tree
        :data="treeData"
        node-key="categoryId"
        default-expand-all
        :props="{ label: 'name', children: 'children' }"
        :expand-on-click-node="false"
      >
        <template #default="{ node, data }">
          <div class="tree-node">
            <span class="tree-label">
              {{ data.name }}
              <el-tag v-if="data.categoryType" size="small" class="ml-1">
                {{ typeLabel(data.categoryType) }}
              </el-tag>
            </span>
            <span class="tree-ops">
              <el-button link type="primary" @click.stop="openDialog(data)">
                子分类
              </el-button>
              <el-button
                link
                type="primary"
                @click.stop="openDialog(data, true)"
              >
                编辑
              </el-button>
              <el-button link type="danger" @click.stop="onDelete(data)">
                删除
              </el-button>
            </span>
          </div>
        </template>
      </el-tree>
      <el-empty v-if="treeData.length === 0" description="暂无分类" />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="460px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="必填" />
        </el-form-item>
        <el-form-item label="英文名">
          <el-input v-model="form.nameEn" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.categoryType" style="width: 160px">
            <el-option label="类型" value="GENRE" />
            <el-option label="标签" value="TAG" />
            <el-option label="主题" value="THEME" />
          </el-select>
        </el-form-item>
        <el-form-item label="父级">
          <el-input :value="parentName" disabled />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { getCategoryTree, saveCategory, updateCategory, deleteCategory } from "@/api/metadata";

const typeFilter = ref("");
const treeData = ref<any[]>([]);

async function loadTree() {
  const res: any = await getCategoryTree(
    typeFilter.value ? { categoryType: typeFilter.value } : {}
  );
  treeData.value = res.data || [];
}

const dialogVisible = ref(false);
const dialogTitle = ref("");
const editing = ref(false);
const parentName = ref("");
const form = reactive({
  categoryId: null as number | null,
  parentId: 0,
  categoryType: "GENRE",
  name: "",
  nameEn: "",
  sort: 0
});

function findName(list: any[], id: number): string {
  for (const item of list) {
    if (item.categoryId === id) return item.name;
    if (item.children && item.children.length) {
      const hit = findName(item.children, id);
      if (hit) return hit;
    }
  }
  return "";
}

function openDialog(node: any, isEdit = false) {
  if (isEdit) {
    Object.assign(form, node, { categoryId: node.categoryId });
    parentName.value = node.parentId
      ? findName(treeData.value, node.parentId)
      : "（一级分类）";
    dialogTitle.value = "编辑分类";
    editing.value = true;
  } else {
    form.categoryId = null;
    form.parentId = node ? node.categoryId : 0;
    form.categoryType = node ? node.categoryType : "GENRE";
    form.name = "";
    form.nameEn = "";
    form.sort = 0;
    parentName.value = node ? node.name : "（无，一级分类）";
    dialogTitle.value = node
      ? `新增「${node.name}」的子分类`
      : "新增一级分类";
    editing.value = false;
  }
  dialogVisible.value = true;
}

function typeLabel(t?: string) {
  if (t === "GENRE") return "类型";
  if (t === "TAG") return "标签";
  if (t === "THEME") return "主题";
  return t || "-";
}

async function onSubmit() {
  if (!form.name) {
    ElMessage.warning("请填写名称");
    return;
  }
  const api = editing.value ? updateCategory : saveCategory;
  const res: any = await api({ ...form });
  if (res.code === 200) {
    ElMessage.success("保存成功");
    dialogVisible.value = false;
    loadTree();
  } else {
    ElMessage.error(res.msg || "保存失败");
  }
}

async function onDelete(data: any) {
  await ElMessageBox.confirm(
    `确认删除「${data.name}」及其所有子分类？`,
    "提示",
    { type: "warning" }
  );
  const res: any = await deleteCategory(data.categoryId);
  if (res.code === 200) {
    ElMessage.success("已删除");
    loadTree();
  } else {
    ElMessage.error(res.msg || "删除失败");
  }
}

onMounted(loadTree);
</script>

<style scoped>
.tree-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding-right: 12px;
}
.tree-label {
  display: inline-flex;
  align-items: center;
}
.ml-1 {
  margin-left: 4px;
}
</style>
