package cn.haowl.hinovel.agent.application.service;

import cn.haowl.hinovel.agent.constant.AgentConstants;
import cn.haowl.hinovel.agent.domain.entity.Agent;
import cn.haowl.hinovel.agent.domain.entity.AgentSkillBinding;
import cn.haowl.hinovel.agent.domain.repository.AgentRepository;
import cn.haowl.hinovel.agent.interfaces.dto.AgentRequest;
import cn.haowl.hinovel.ai.application.llm.LlmProviderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.haowl.hinovel.agent.constant.SkillConstants.AUTHOR_STYLE_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.CHAPTER_REVIEW_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.DE_AI_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.DIALOGUE_SKILL_KEY;
import static cn.haowl.hinovel.agent.constant.SkillConstants.EDITING_TEMPLATE_ID;
import static cn.haowl.hinovel.agent.constant.SkillConstants.WRITING_TEMPLATE_ID;
import static cn.haowl.hinovel.agent.enums.AgentErrorCodeConstants.AGENT_BUILTIN_CANNOT_DELETE;
import static cn.haowl.hinovel.agent.enums.AgentErrorCodeConstants.AGENT_NOT_OWNED;
import static cn.haowl.hinovel.common.exception.enums.GlobalErrorCodeConstants.NOT_FOUND;
import static cn.haowl.hinovel.common.exception.util.ServiceExceptionUtil.exception;

/**
 * Agent 管理应用服务。
 *
 * 协调领域层完成 Agent 的创建、更新、删除和查询，
 * 通过仓储接口访问数据，使用领域实体的工厂方法和富方法操作业务逻辑。
 */
@Slf4j
@Service
public class AgentService {

    /**
     * Agent 持久化。
     */
    @Autowired
    private AgentRepository agentRepository;

    /**
     * 内置 Skill 挂载。
     */
    @Autowired
    private SkillService skillService;

    /**
     * LLM 提供方归属校验。
     */
    @Autowired
    private LlmProviderService llmProviderService;

    /**
     * 创建 Agent。
     *
     * @param userId  用户 ID
     * @param request 创建请求
     * @return 创建的 Agent
     */
    @Transactional(rollbackFor = Exception.class)
    public Agent create(Long userId, AgentRequest request) {
        llmProviderService.validateOwnership(request.getLlmProviderId(), userId);
        Agent agent =
            Agent.createUserAgent(
                userId, request.getName(),
                request.getDescription(), request.getSystemPrompt());

        applyModelConfig(agent, request);

        agent = agentRepository.save(agent);
        List<String> skillKeys = request.getSkillKeys();
        if (skillKeys == null && WRITING_TEMPLATE_ID.equals(request.getRoleId())) {
            skillKeys = List.of(DE_AI_SKILL_KEY, DIALOGUE_SKILL_KEY, AUTHOR_STYLE_SKILL_KEY);
        } else if (skillKeys == null && EDITING_TEMPLATE_ID.equals(request.getRoleId())) {
            skillKeys = List.of(CHAPTER_REVIEW_SKILL_KEY);
        }
        applySkillBindings(agent, skillKeys);
        log.info("[create][Agent 创建成功: id={}, userId={}]", agent.getId(), userId);
        return agent;
    }

    /**
     * 获取用户的 Agent 列表（用户自建 + 内置，内置 Agent 对所有用户可见）。
     *
     * @param userId 用户 ID
     * @return Agent 列表
     */
    public List<Agent> listByUser(Long userId) {
        return agentRepository.findAvailableByUserId(userId);
    }

    /**
     * 获取所有内置 Agent 列表。
     *
     * @return 内置 Agent 列表
     */
    public List<Agent> listBuiltin() {
        List<Agent> agents = agentRepository.findBuiltinAgents();
        fillSkillKeys(agents);
        return agents;
    }

    /**
     * 获取当前用户可用的所有 Agent（自建 + 内置）。
     *
     * @param userId 用户 ID
     * @return Agent 列表
     */
    public List<Agent> listAvailable(Long userId) {
        List<Agent> agents = agentRepository.findAvailableByUserId(userId);
        fillSkillKeys(agents);
        return agents;
    }

    /**
     * 获取 Agent 详情。
     *
     * @param agentId Agent ID
     * @param userId  用户 ID
     * @return Agent 实体
     */
    public Agent getById(Long agentId, Long userId) {
        Agent agent = agentRepository.findById(agentId)
            .orElseThrow(() -> exception(NOT_FOUND));

        // 权限校验：非内置 Agent 只能被创建者访问
        if (!agent.isAvailableTo(userId)) {
            throw exception(AGENT_NOT_OWNED);
        }
        agent.setSkillKeys(skillService.listBoundSkillKeys(agent.getId()));
        return agent;
    }

    /**
     * 更新 Agent（内置 Agent 允许修改，但不校验 userId）。
     *
     * @param agentId Agent ID
     * @param userId  用户 ID
     * @param request 更新请求
     * @return 更新后的 Agent
     */
    @Transactional(rollbackFor = Exception.class)
    public Agent update(Long agentId, Long userId, AgentRequest request) {
        Agent agent = agentRepository.findByIdForUpdate(agentId)
            .orElseThrow(() -> exception(NOT_FOUND));

        // 内置 Agent 所有用户均可修改；用户自建 Agent 仅限创建者修改
        if (!agent.isAvailableTo(userId)) {
            throw exception(AGENT_NOT_OWNED);
        }
        llmProviderService.validateOwnership(request.getLlmProviderId(), userId);

        agent.updateName(request.getName());
        agent.updateDescription(request.getDescription());
        agent.updateSystemPrompt(request.getSystemPrompt());
        applyModelConfig(agent, request);

        agent = agentRepository.save(agent);

        // 按传入的 skillKeys 替换绑定（null 表示不修改）
        applySkillBindings(agent, request.getSkillKeys());

        log.info("[update][Agent 更新成功: id={}]", agentId);
        return agent;
    }

    /**
     * 删除当前用户自建的 Agent。
     *
     * @param agentId Agent ID
     * @param userId  用户 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long agentId, Long userId) {
        Agent agent = agentRepository.findByIdForUpdate(agentId)
            .orElseThrow(() -> exception(NOT_FOUND));

        if (agent.isBuiltin()) {
            throw exception(AGENT_BUILTIN_CANNOT_DELETE);
        }
        if (!agent.isAvailableTo(userId)) {
            throw exception(AGENT_NOT_OWNED);
        }

        agentRepository.deleteById(agentId);
        skillService.replaceAgentBindings(agentId, List.of());
        log.info("[delete][Agent 删除成功: id={}]", agentId);
    }

    /**
     * 获取内置小说创作 Agent。
     *
     * @return 内置小说 Agent 实体
     */
    public Agent getBuiltinNovelAgent() {
        return agentRepository.findBuiltinByName(AgentConstants.BUILTIN_AGENT_NOVEL_ASSISTANT)
            .orElseThrow(() -> exception(NOT_FOUND, "内置小说 Agent 未初始化，请联系管理员"));
    }

    /**
     * 获取内置面试助手 Agent。
     *
     * @return 内置面试助手 Agent 实体
     */
    public Agent getBuiltinInterviewAgent() {
        return agentRepository.findBuiltinByName(AgentConstants.BUILTIN_AGENT_INTERVIEW_ASSISTANT)
            .orElseThrow(() -> exception(NOT_FOUND, "内置面试助手 Agent 未初始化，请联系管理员"));
    }

    /**
     * 应用创建和更新共用的模型配置。
     */
    private void applyModelConfig(Agent agent, AgentRequest request) {
        agent.configureModel(request.getLlmProviderId(), request.getModelName());
        agent.setCustomBaseUrl(request.getCustomBaseUrl());
        agent.configureTemperature(request.getTemperature());
        agent.configureMaxTokens(request.getMaxTokens());
        agent.setTopP(request.getTopP());
        agent.setRoleId(request.getRoleId());
        if (request.getMaxIterations() != null) {
            agent.setMaxIterations(request.getMaxIterations());
        }
    }

    /**
     * 按请求中的 skillKeys 替换 Agent 绑定，并把最终绑定回填到返回体。
     *
     * @param agent    Agent 实体
     * @param skillKeys 请求中的 Skill 键列表，null 表示不修改
     */
    private void applySkillBindings(Agent agent, List<String> skillKeys) {
        if (skillKeys != null) {
            skillService.replaceAgentBindings(agent.getId(), skillKeys);
        }
        agent.setSkillKeys(skillService.listBoundSkillKeys(agent.getId()));
    }

    /**
     * 批量填充 Agent 列表的 skillKeys。
     *
     * @param agents Agent 列表
     */
    private void fillSkillKeys(List<Agent> agents) {
        if (agents == null || agents.isEmpty()) {
            return;
        }
        List<Long> agentIds = agents.stream().map(Agent::getId).toList();
        Map<Long, List<String>> skillKeysByAgent = skillService.listBindings(agentIds).stream()
            .collect(Collectors.groupingBy(AgentSkillBinding::getAgentId,
                Collectors.mapping(AgentSkillBinding::getSkillKey, Collectors.toList())));
        for (Agent agent : agents) {
            agent.setSkillKeys(List.copyOf(skillKeysByAgent.getOrDefault(agent.getId(), List.of())));
        }
    }
}
