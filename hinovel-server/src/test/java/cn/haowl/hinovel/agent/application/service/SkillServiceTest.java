package cn.haowl.hinovel.agent.application.service;

import cn.haowl.hinovel.agent.domain.entity.AgentSkill;
import cn.haowl.hinovel.agent.domain.repository.SkillRepository;
import cn.haowl.hinovel.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 内置 Skill 目录和挂载验证。
 */
@ExtendWith(MockitoExtension.class)
class SkillServiceTest {

    /**
     * Skill 挂载仓储替身。
     */
    @Mock
    private SkillRepository skillRepository;

    /**
     * 待验证的 Skill 服务。
     */
    @InjectMocks
    private SkillService skillService;

    /**
     * 初始化内置 Skill 目录。
     */
    @BeforeEach
    void loadCatalog() {
        skillService.loadCatalog();
    }

    /**
     * 验证目录从资源读取全部内置 Skill。
     */
    @Test
    void catalogReturnsStableEntriesWithoutQueryingTheDatabase() {
        List<AgentSkill> items = skillService.listBuiltin();

        assertEquals(List.of("cold-suspense", "warm-narrative", "fiction-humanizer", "character-dialogue", "author-voice", "chapter-review"), items.stream().map(AgentSkill::getKey).toList());
        assertEquals(List.of("冷峻悬疑", "温暖细腻", "去 AI 味", "人物对白", "作者文风", "章节审稿"),
                items.stream().map(AgentSkill::getName).toList());
        assertTrue(items.stream().noneMatch(item -> item.getDescription().isBlank()));
        verifyNoInteractions(skillRepository);
    }

    /**
     * 验证稳定键 对应各自的正文。
     */
    @Test
    void resourceContentMatchesCatalog() {
        assertTrue(skillService.readContent("cold-suspense").contains("未解决的事实"));
        assertTrue(skillService.readContent("warm-narrative").contains("共同记忆"));
        assertTrue(skillService.readContent("fiction-humanizer").contains("删去重复解释"));
        assertTrue(skillService.readContent("character-dialogue").contains("明面目的"));
        assertTrue(skillService.readContent("author-voice").contains("作者改稿"));
        assertTrue(skillService.readContent("chapter-review").contains("知识或能力越界"));
    }

    /**
     * 验证无效 Skill 键 拒绝整次替换。
     */
    @Test
    void unknownOrNullIdRejectsTheWholeReplacement() {
        assertEquals(1003011001, assertThrows(BusinessException.class,
                () -> skillService.replaceAgentBindings(10L, List.of("cold-suspense", "unknown-skill"))).getCode());
        assertEquals(1003011001, assertThrows(BusinessException.class,
                () -> skillService.replaceAgentBindings(10L, Arrays.asList("cold-suspense", null))).getCode());
        verifyNoInteractions(skillRepository);
    }

    /**
     * 验证挂载保存前去掉重复 ID。
     */
    @Test
    void duplicateIdsAreRemovedBeforeSaving() {
        skillService.replaceAgentBindings(10L, List.of("cold-suspense", "fiction-humanizer", "cold-suspense"));

        verify(skillRepository).replaceBindings(10L, List.of("cold-suspense", "fiction-humanizer"));
    }

    /**
     * 验证挂载参数为空与空列表的区别。
     */
    @Test
    void nullKeepsBindingsAndEmptyClearsBindings() {
        skillService.replaceAgentBindings(10L, null);
        verifyNoInteractions(skillRepository);

        skillService.replaceAgentBindings(10L, List.of());
        verify(skillRepository).replaceBindings(10L, List.of());
    }
}
