package cn.haowl.hinovel.agent.application.service;

import cn.haowl.hinovel.agent.domain.entity.AgentSkill;
import cn.haowl.hinovel.agent.domain.entity.AgentSkillBinding;
import cn.haowl.hinovel.agent.domain.repository.SkillRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.haowl.hinovel.agent.constant.SkillConstants.AUTHOR_STYLE_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.CHAPTER_REVIEW_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.COLD_SUSPENSE_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.DE_AI_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.DIALOGUE_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.WARM_NARRATIVE_SKILL_KEY;
import static cn.haowl.hinovel.agent.enums.SkillErrorCodeConstants.SKILL_NOT_EXISTS;
import static cn.haowl.hinovel.common.exception.util.ServiceExceptionUtil.exception;

/**
 * @author : haowl
 * @date : 2026/11/12 16:02
 * @desc : 内置 Skill 目录、正文读取和 Agent 挂载
 */
@Service
public class SkillService {

    /**
     * 持久化 Agent 的 Skill 挂载。
     */
    @Autowired
    private SkillRepository skillRepository;

    /**
     * 按稳定键索引已校验的目录元数据。
     */
    private Map<String, AgentSkill> catalog;

    /**
     * 启动时校验目录及所有正文。
     */
    @PostConstruct
    void loadCatalog() {
        try (var input = new ClassPathResource("skills/catalog.json").getInputStream()) {
            Map<String, AgentSkill> entries = new LinkedHashMap<>();
            List<AgentSkill> skills = new ObjectMapper().readValue(input, new TypeReference<>() {});
            for (AgentSkill skill : skills) {
                if (skill.getName() == null || skill.getName().isBlank()
                        || skill.getDescription() == null || skill.getDescription().isBlank()
                        || skill.getKey() == null || !skill.getKey().matches("[a-z0-9]+(?:-[a-z0-9]+)*")
                        || entries.putIfAbsent(skill.getKey(), skill) != null
                        || readResource(skill).isBlank()) {
                    throw new IllegalStateException("内置 Skill 资源无效，key=" + skill.getKey());
                }
            }
            if (!entries.keySet().equals(Set.of(COLD_SUSPENSE_SKILL_KEY, WARM_NARRATIVE_SKILL_KEY,
                    DE_AI_SKILL_KEY, DIALOGUE_SKILL_KEY, AUTHOR_STYLE_SKILL_KEY, CHAPTER_REVIEW_SKILL_KEY))
                    || skills.stream().map(AgentSkill::getName).distinct().count() != skills.size()) {
                throw new IllegalStateException("内置 Skill 目录的键或名称无效");
            }
            catalog = Collections.unmodifiableMap(entries);
        } catch (IOException e) {
            throw new UncheckedIOException("无法初始化内置 Skill 目录", e);
        }
    }

    /**
     * 按目录顺序返回内置 Skill 元数据。
     */
    public List<AgentSkill> listBuiltin() {
        return List.copyOf(catalog.values());
    }

    /**
     * 在 Read Tool 校验挂载后读取完整正文。
     */
    public String readContent(String skillKey) {
        AgentSkill skill = skillKey == null ? null : catalog.get(skillKey);
        if (skill == null) {
            throw exception(SKILL_NOT_EXISTS);
        }
        try {
            String content = readResource(skill);
            if (content.isBlank()) {
                throw new IllegalStateException("内置 Skill 正文为空，key=" + skillKey);
            }
            return content;
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取内置 Skill，key=" + skillKey, e);
        }
    }

    /**
     * 查询 Agent 的有效挂载。
     */
    public List<String> listBoundSkillKeys(Long agentId) {
        return skillRepository.findSkillKeysByAgentId(agentId).stream().filter(catalog::containsKey).toList();
    }

    /**
     * 批量查询 Agent 的有效挂载。
     */
    public List<AgentSkillBinding> listBindings(Collection<Long> agentIds) {
        return skillRepository.findByAgentIds(agentIds).stream()
            .filter(binding -> catalog.containsKey(binding.getSkillKey()))
            .toList();
    }

    /**
     * 查询当前 Agent 已挂载的内置 Skill 元数据。
     */
    public List<AgentSkill> listBoundSkills(Long agentId) {
        return listBoundSkillKeys(agentId).stream().map(catalog::get).toList();
    }

    /**
     * 验证并替换调用方已获准编辑的 Agent 的挂载。
     */
    public void replaceAgentBindings(Long agentId, List<String> skillKeys) {
        if (skillKeys == null) {
            return;
        }
        List<String> keys = skillKeys.stream().distinct().toList();
        if (keys.stream().anyMatch(key -> key == null || !catalog.containsKey(key))) {
            throw exception(SKILL_NOT_EXISTS);
        }
        skillRepository.replaceBindings(agentId, keys);
    }

    /**
     * 以 UTF-8 读取 classpath 内的正文。
     */
    private String readResource(AgentSkill skill) throws IOException {
        return new ClassPathResource("skills/" + skill.getKey() + "/SKILL.md")
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
