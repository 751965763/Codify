import { requestClient } from '#/api/request';

/**
 * 学生分组 API（V1.2 G1，/api/v1 下分组相关端点）。
 *
 * 同一课程内一名学生只能属于一个小组；小组不共享工作区，仅作为
 * 作业发布（G2）与评分（G3）的维度。
 */
export namespace GroupApi {
  export interface GroupDTO {
    classId: null | number;
    className: null | string;
    courseId: number;
    createdAt: string;
    description: null | string;
    id: number;
    leaderName: null | string;
    leaderUserId: null | number;
    memberCount: number;
    name: string;
    /** 1 启用 / 0 归档 */
    status: number;
  }

  export interface GroupMemberDTO {
    classId: null | number;
    className: null | string;
    joinedAt: string;
    /** LEADER 组长 / MEMBER 组员 */
    memberRole: 'LEADER' | 'MEMBER';
    nickname: null | string;
    userId: number;
    username: string;
  }

  export interface UngroupedStudentDTO {
    classId: null | number;
    className: null | string;
    nickname: null | string;
    userId: number;
    username: string;
  }

  export interface GroupCreateRequest {
    classId?: null | number;
    description?: string;
    name: string;
  }

  export interface GroupUpdateRequest {
    classId?: null | number;
    description?: string;
    name?: string;
    status?: number;
  }

  export interface GroupMemberAddResult {
    added: number;
    alreadyGrouped: number[];
    notEnrolled: number[];
  }
}

export async function listGroups(courseId: number) {
  return requestClient.get<GroupApi.GroupDTO[]>(
    `/v1/courses/${courseId}/groups`,
  );
}

export async function createGroup(
  courseId: number,
  data: GroupApi.GroupCreateRequest,
) {
  return requestClient.post<GroupApi.GroupDTO>(
    `/v1/courses/${courseId}/groups`,
    data,
  );
}

export async function updateGroup(
  groupId: number,
  data: GroupApi.GroupUpdateRequest,
) {
  return requestClient.put<GroupApi.GroupDTO>(`/v1/groups/${groupId}`, data);
}

export async function deleteGroup(groupId: number) {
  return requestClient.delete<void>(`/v1/groups/${groupId}`);
}

export async function listMembers(groupId: number) {
  return requestClient.get<GroupApi.GroupMemberDTO[]>(
    `/v1/groups/${groupId}/members`,
  );
}

export async function addMembers(groupId: number, userIds: number[]) {
  return requestClient.post<GroupApi.GroupMemberAddResult>(
    `/v1/groups/${groupId}/members`,
    { userIds },
  );
}

export async function removeMember(groupId: number, userId: number) {
  return requestClient.delete<void>(
    `/v1/groups/${groupId}/members/${userId}`,
  );
}

export async function setLeader(groupId: number, userId: number) {
  return requestClient.put<void>(`/v1/groups/${groupId}/leader`, { userId });
}

export async function listUngroupedStudents(courseId: number) {
  return requestClient.get<GroupApi.UngroupedStudentDTO[]>(
    `/v1/courses/${courseId}/groups/ungrouped-students`,
  );
}

export const groupApi = {
  addMembers,
  createGroup,
  deleteGroup,
  listGroups,
  listMembers,
  listUngroupedStudents,
  removeMember,
  setLeader,
  updateGroup,
};
