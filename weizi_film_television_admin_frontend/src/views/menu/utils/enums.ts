import type { OptionsType } from "@/components/ReSegmented";
import { transformI18n } from "@/plugins/i18n";
import { computed, reactive } from "vue";

const menuTypeOptions = reactive([
  {
    value: 0,
    label: computed(() => transformI18n("type.menu.directory"))
  },
  {
    value: 1,
    label: computed(() => transformI18n("type.menu.menu"))
  },
  {
    value: 2,
    label: computed(() => transformI18n("type.menu.button"))
  }
]);

const statusOptions = reactive([
  {
    value: false,
    label: computed(() => transformI18n("type.status.enable")),
    tip: computed(() => transformI18n("module.menuManagement.enableTips"))
  },
  {
    value: true,
    label: computed(() => transformI18n("type.status.disable")),
    tip: computed(() => transformI18n("module.menuManagement.disableTips"))
  }
]);

export { menuTypeOptions, statusOptions };
