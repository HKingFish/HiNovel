package cn.haowl.hinovel.agent.infrastructure.agent;

import cn.haowl.hinovel.agent.domain.entity.AgentSkill;

import java.util.List;

import static cn.haowl.hinovel.agent.constant.SkillConstants.DE_AI_SKILL_KEY;

/**
 * @author : haowl
 * @date : 2026/11/12 16:02
 * @desc : 拼装 Agent 的 Skill 指令与目录元数据
 */
public final class AgentSkillPrompts {

    /**
     * 限制常量或工具类实例化。
     */
    private AgentSkillPrompts() {
    }

    /**
     * 初始 System Prompt 仅公开挂载名称和描述。
     */
    public static String buildSkillSection(List<AgentSkill> skills) {
        StringBuilder section = new StringBuilder("\n\n【Skill 使用规则】\n");
        section.append("若用户明确指定写作风格，按名称查找匹配的已挂载 Skill。")
                .append("无匹配或读取失败时继续生成，并简洁说明本次未加载用户指定的风格 Skill。");
        if (!skills.isEmpty()) {
            section.append("\n已挂载的 Skill：\n");
            for (AgentSkill skill : skills) {
                section.append("- ").append(skill.getName()).append("：").append(skill.getDescription()).append('\n');
            }
            section.append("按当前任务与目录描述匹配 Skill。涉及去 AI 味诊断、人物对白、依据样稿匹配文风或章节审稿时，")
                    .append("先用 loadSkill 读取对应的已挂载 Skill，再处理任务。")
                    .append("遵循当前任务要求的输出格式及修改范围。")
                    .append("已随当前执行提供的 Skill 无需再次读取。");
            if (skills.stream().anyMatch(skill -> DE_AI_SKILL_KEY.equals(skill.getKey()))) {
                section.append("直接写作或润色时，如本次执行尚未提供去 AI 味的读取结果，先用 loadSkill 读取。");
            }
        }
        return section.toString();
    }
}
