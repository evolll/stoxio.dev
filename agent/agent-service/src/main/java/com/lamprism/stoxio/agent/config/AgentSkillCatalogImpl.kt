package com.lamprism.stoxio.agent.config

import dev.langchain4j.service.tool.ToolProvider
import dev.langchain4j.skills.ClassPathSkillLoader
import dev.langchain4j.skills.Skill
import dev.langchain4j.skills.Skills
import org.springframework.stereotype.Component

/**
 * Loads versioned, read-only skills from the application classpath.
 *
 * @author RollW
 */
@Component
class AgentSkillCatalogImpl : AgentSkillCatalog {

    private val skills: Skills

    init {
        val loadedSkills = ClassPathSkillLoader.loadSkills(SKILLS_DIRECTORY)
            .sortedBy { it.name() }
        validate(loadedSkills)
        skills = Skills.from(loadedSkills)
    }

    override fun formatAvailableSkills(): String = skills.formatAvailableSkills()

    override fun toolProvider(): ToolProvider = skills.toolProvider()

    private fun validate(loadedSkills: List<Skill>) {
        if (loadedSkills.isEmpty()) {
            throw IllegalStateException("No agent skills found in classpath directory: $SKILLS_DIRECTORY")
        }
        val names = loadedSkills.map { it.name() }
        val duplicateNames = names.groupingBy { it }.eachCount()
            .filterValues { count -> count > 1 }
            .keys
        if (duplicateNames.isNotEmpty()) {
            throw IllegalStateException("Duplicate advisor skill names: ${duplicateNames.sorted()}")
        }
    }

    companion object {
        private const val SKILLS_DIRECTORY = "skills"
    }
}
