import { defineStore } from 'pinia';
import { ref } from 'vue';

/** 练习页状态 */
export type ExerciseStatus =
  | 'idle'
  | 'practicing'
  | 'submitting'
  | 'graded'
  | 'finished';

/**
 * 上机练习页状态管理（Pinia Store）。
 *
 * <p>管理练习页面的生命周期状态：题目ID、主机ID、练习记录ID、提交状态。
 * 由练习页面（exercise/index.vue）在路由进入时初始化，提交评分后更新。
 */
export const useExerciseStore = defineStore('shellforge-exercise', () => {
  /** 当前练习题目 ID */
  const questionId = ref<number>(0);

  /** 当前练习主机 ID */
  const hostId = ref<number>(0);

  /** 练习记录 ID（进入练习页时创建 IN_PROGRESS 记录后赋值） */
  const examRecordId = ref<number>(0);

  /** 练习状态 */
  const status = ref<ExerciseStatus>('idle');

  /** 初始化练习会话 */
  function startExercise(qId: number, hId: number) {
    questionId.value = qId;
    hostId.value = hId;
    examRecordId.value = 0;
    status.value = 'practicing';
  }

  /** 设置练习记录 ID */
  function setExamRecordId(recordId: number) {
    examRecordId.value = recordId;
  }

  /** 切换为提交中状态 */
  function setSubmitting() {
    status.value = 'submitting';
  }

  /** 切换为已评分状态 */
  function setGraded() {
    status.value = 'graded';
  }

  /** V14 完成练习：切换为已完成状态（提交凭证并结束记录后调用） */
  function setFinished() {
    status.value = 'finished';
  }

  /** 重置练习状态 */
  function reset() {
    questionId.value = 0;
    hostId.value = 0;
    examRecordId.value = 0;
    status.value = 'idle';
  }

  return {
    questionId,
    hostId,
    examRecordId,
    status,
    startExercise,
    setExamRecordId,
    setSubmitting,
    setGraded,
    setFinished,
    reset,
  };
});
