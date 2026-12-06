package cn.haowl.hinovel.agent.domain.repository;

import cn.haowl.hinovel.agent.domain.entity.AgentSkillBinding;

import java.util.Collection;
import java.util.List;

/**
 * @author : haowl
 * @date : 2026/11/12 16:02
 * @desc : Agent 的 Skill 挂载仓储
 */
public interface SkillRepository {

    /**
     * 查询 Agent 的 Skill 键。
     */
    List<String> findSkillKeysByAgentId(Long agentId);

    /**
     * 批量查询 Agent 的 Skill 挂载。
     */
    List<AgentSkillBinding> findByAgentIds(Collection<Long> agentIds);

    /**
     * 整体替换挂载，空集合表示清空。
     */
    void replaceBindings(Long agentId, Collection<String> skillKeys);
}
