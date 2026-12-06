package cn.haowl.hinovel.agent.application.service;

import cn.haowl.hinovel.agent.domain.entity.Agent;
import cn.haowl.hinovel.agent.domain.entity.AgentSkillBinding;
import cn.haowl.hinovel.agent.domain.repository.AgentRepository;
import cn.haowl.hinovel.agent.interfaces.dto.AgentRequest;
import cn.haowl.hinovel.ai.application.llm.LlmProviderService;
import cn.haowl.hinovel.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AgentService 与 Skill 绑定的单元测试。
 *
 * 覆盖 skillKeys 的三种语义：未传表示不修改、空数组表示清空、有效列表表示替换。
 */
@ExtendWith(MockitoExtension.class)
class AgentServiceSkillBindingTest {

    /**
     * 测试用户 ID。
     */
    private static final Long USER_ID = 1L;

    /**
     * 测试 Agent ID。
     */
    private static final Long AGENT_ID = 10L;

    /**
     * Agent 仓储替身。
     */
    @Mock
    private AgentRepository agentRepository;

    /**
     * 待验证的 Skill 服务。
     */
    @Mock
    private SkillService skillService;

    /**
     * 模型提供方服务替身。
     */
    @Mock
    private LlmProviderService llmProviderService;

    /**
     * 待验证的 Agent 服务。
     */
    @InjectMocks
    private AgentService agentService;

    /**
     * 验证创作模板默认挂载三个写作 Skill。
     */
    @Test
    void createFromWritingTemplateDefaultsToWritingSkills() {
        AgentRequest request = request(null);
        request.setRoleId(101L);
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> {
            Agent saved = invocation.getArgument(0);
            saved.setId(AGENT_ID);
            return saved;
        });
        when(skillService.listBoundSkillKeys(AGENT_ID)).thenReturn(List.of("fiction-humanizer", "character-dialogue", "author-voice"));

        Agent result = agentService.create(USER_ID, request);

        verify(skillService).replaceAgentBindings(AGENT_ID, List.of("fiction-humanizer", "character-dialogue", "author-voice"));
        assertEquals(List.of("fiction-humanizer", "character-dialogue", "author-voice"), result.getSkillKeys());
    }

    /** 验证审核模板默认挂载章节审稿。 */
    @Test
    void createFromEditingTemplateDefaultsToChapterReview() {
        AgentRequest request = request(null);
        request.setRoleId(103L);
        when(agentRepository.save(any(Agent.class))).thenReturn(existingAgent());
        when(skillService.listBoundSkillKeys(AGENT_ID)).thenReturn(List.of("chapter-review"));

        assertEquals(List.of("chapter-review"), agentService.create(USER_ID, request).getSkillKeys());
        verify(skillService).replaceAgentBindings(AGENT_ID, List.of("chapter-review"));
    }

    /**
     * 验证空列表能覆盖模板默认挂载。
     */
    @Test
    void explicitEmptyListOverridesWritingTemplateDefault() {
        AgentRequest request = request(List.of());
        request.setRoleId(101L);
        when(agentRepository.save(any(Agent.class))).thenReturn(existingAgent());

        assertTrue(agentService.create(USER_ID, request).getSkillKeys().isEmpty());
        verify(skillService).replaceAgentBindings(AGENT_ID, List.of());
    }

    /**
     * 验证无匹配模板时保持挂载为空。
     */
    @Test
    void createWithoutRecognizedTemplateLeavesBindingEmpty() {
        AgentRequest request = request(null);
        when(agentRepository.save(any(Agent.class))).thenReturn(existingAgent());

        assertTrue(agentService.create(USER_ID, request).getSkillKeys().isEmpty());
        verify(skillService, never()).replaceAgentBindings(anyLong(), any());
    }

    /**
     * 验证用户无法修改他人的挂载。
     */
    @Test
    void viewerCannotChangeAnotherUsersBindings() {
        when(agentRepository.findByIdForUpdate(AGENT_ID)).thenReturn(Optional.of(existingAgent()));

        assertEquals(1003010003, assertThrows(BusinessException.class,
                () -> agentService.update(AGENT_ID, 2L, request(List.of("cold-suspense")))).getCode());
        verify(skillService, never()).replaceAgentBindings(anyLong(), any());
        verify(agentRepository, never()).save(any(Agent.class));
    }

    /**
     * 验证内置模板列表回填挂载。
     */
    @Test
    void listBuiltinFillsTemplateBindings() {
        Agent template = existingAgent();
        when(agentRepository.findBuiltinAgents()).thenReturn(List.of(template));
        when(skillService.listBindings(List.of(AGENT_ID))).thenReturn(List.of(binding("fiction-humanizer")));

        assertEquals(List.of("fiction-humanizer"), agentService.listBuiltin().getFirst().getSkillKeys());
    }

    /**
     * 验证省略 Skill ID 时保留挂载。
     */
    @Test
    void updateWithoutSkillKeysKeepsBindings() {
        Agent agent = existingAgent();
        when(agentRepository.findByIdForUpdate(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(skillService.listBoundSkillKeys(AGENT_ID)).thenReturn(List.of("cold-suspense"));

        Agent result = agentService.update(AGENT_ID, USER_ID, request(null));

        verify(skillService, never()).replaceAgentBindings(anyLong(), any());
        assertEquals(List.of("cold-suspense"), result.getSkillKeys());
    }

    /**
     * 验证空列表会清除已有挂载。
     */
    @Test
    void updateWithEmptySkillKeysClearsBindings() {
        Agent agent = existingAgent();
        when(agentRepository.findByIdForUpdate(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(skillService.listBoundSkillKeys(AGENT_ID)).thenReturn(List.of());

        Agent result = agentService.update(AGENT_ID, USER_ID, request(List.of()));

        verify(skillService).replaceAgentBindings(AGENT_ID, List.of());
        assertTrue(result.getSkillKeys().isEmpty());
    }

    /**
     * 验证新列表会替换已有挂载。
     */
    @Test
    void updateWithSkillKeysReplacesBindings() {
        Agent agent = existingAgent();
        when(agentRepository.findByIdForUpdate(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(skillService.listBoundSkillKeys(AGENT_ID)).thenReturn(List.of("cold-suspense", "warm-narrative"));

        Agent result = agentService.update(AGENT_ID, USER_ID, request(List.of("cold-suspense", "warm-narrative")));

        verify(skillService).replaceAgentBindings(AGENT_ID, List.of("cold-suspense", "warm-narrative"));
        assertEquals(List.of("cold-suspense", "warm-narrative"), result.getSkillKeys());
    }

    /**
     * 验证可用列表按 Agent 回填挂载。
     */
    @Test
    void listAvailableFillsSkillKeysPerAgent() {
        Agent first = existingAgent();
        Agent second = existingAgent();
        second.setId(11L);
        when(agentRepository.findAvailableByUserId(USER_ID)).thenReturn(List.of(first, second));
        when(skillService.listBindings(List.of(AGENT_ID, 11L)))
            .thenReturn(List.of(binding("cold-suspense")));

        List<Agent> agents = agentService.listAvailable(USER_ID);

        assertEquals(List.of("cold-suspense"), agents.get(0).getSkillKeys());
        assertTrue(agents.get(1).getSkillKeys().isEmpty());
    }

    /**
     * 构建测试 Agent 的挂载关系。
     */
    private AgentSkillBinding binding(String skillKey) {
        AgentSkillBinding binding = new AgentSkillBinding();
        binding.setAgentId(AGENT_ID);
        binding.setSkillKey(skillKey);
        return binding;
    }

    /**
     * 构建已保存的测试 Agent。
     */
    private Agent existingAgent() {
        Agent agent = Agent.createUserAgent(USER_ID, "我的写作助手", "描述", "你是写作助手");
        agent.setId(AGENT_ID);
        return agent;
    }

    /**
     * 构建指定 Skill 挂载的请求。
     */
    private AgentRequest request(List<String> skillKeys) {
        AgentRequest request = new AgentRequest();
        request.setName("我的写作助手");
        request.setDescription("描述");
        request.setSystemPrompt("你是写作助手");
        request.setLlmProviderId(202L);
        request.setModelName("deepseek-chat");
        request.setSkillKeys(skillKeys);
        return request;
    }
}
