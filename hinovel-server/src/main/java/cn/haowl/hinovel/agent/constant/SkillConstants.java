package cn.haowl.hinovel.agent.constant;

/**
 * @author : haowl
 * @date : 2026/11/12 16:02
 * @desc : Skill 目录及 Read Tool 的共享常量
 */
public final class SkillConstants {

    /**
     * 冷峻悬疑 Skill 的稳定目录键。
     */
    public static final String COLD_SUSPENSE_SKILL_KEY = "cold-suspense";

    /**
     * 温暖细腻 Skill 的稳定目录键。
     */
    public static final String WARM_NARRATIVE_SKILL_KEY = "warm-narrative";

    /**
     * 去 AI 味 Skill 的稳定目录键。
     */
    public static final String DE_AI_SKILL_KEY = "fiction-humanizer";

    /**
     * 人物对白 Skill 的稳定目录键。
     */
    public static final String DIALOGUE_SKILL_KEY = "character-dialogue";

    /**
     * 作者文风 Skill 的稳定目录键。
     */
    public static final String AUTHOR_STYLE_SKILL_KEY = "author-voice";

    /**
     * 章节审稿 Skill 的稳定目录键。
     */
    public static final String CHAPTER_REVIEW_SKILL_KEY = "chapter-review";

    /**
     * 初始化数据中的小说创作模板 ID。
     */
    public static final Long WRITING_TEMPLATE_ID = 101L;

    /**
     * 初始化数据中的内容审核模板 ID。
     */
    public static final Long EDITING_TEMPLATE_ID = 103L;

    /**
     * Read Tool 的失败结果编码。
     */
    public static final String SKILL_READ_FAILED = "SKILL_READ_FAILED";

    /**
     * 限制常量或工具类实例化。
     */
    private SkillConstants() {
    }
}
