// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ai

/**
 * One AI service and the names its apps and websites look up. [mark] is the one- or two-letter wordmark used
 * when there is no logo. [apps] are its Android apps, [web] its chat page.
 */
data class AiService(
    val id: String,
    val name: String,
    val vendor: String,
    val domains: List<String>,
    val mark: String,
    val web: String? = null,
    val apps: List<String> = emptyList(),
    val patterns: List<Regex> = emptyList(),
)

/**
 * The maintained list of AI services the phone's DNS shield recognises. A lookup matches a service when the name
 * is one of its domains or ends in ".domain"; the longest matching domain wins, so "copilot.microsoft.com" is
 * Copilot even though nothing else from microsoft.com is listed. Pure, for the unit tests.
 */
object AiServices {
    val all: List<AiService> = listOf(
        AiService("openai", "ChatGPT", "OpenAI", listOf("openai.com", "chatgpt.com", "oaiusercontent.com", "oaistatic.com", "sora.com", "chat.com"), "AI",
            "https://chatgpt.com", listOf("com.openai.chatgpt")),
        AiService("azure_openai", "Azure OpenAI", "Microsoft", listOf("openai.azure.com", "cognitiveservices.azure.com"), "Az"),
        AiService("anthropic", "Claude", "Anthropic", listOf("anthropic.com", "claude.ai", "claude.com", "claudeusercontent.com"), "C",
            "https://claude.ai", listOf("com.anthropic.claude")),
        AiService("gemini", "Gemini", "Google", listOf("gemini.google.com", "gemini.google", "generativelanguage.googleapis.com", "aistudio.google.com",
            "bard.google.com", "makersuite.google.com", "alkalimakersuite-pa.clients6.google.com", "notebooklm.google.com", "notebooklm.google",
            "aiplatform.googleapis.com"), "G", "https://gemini.google.com", listOf("com.google.android.apps.bard")),
        AiService("copilot", "Copilot", "Microsoft", listOf("copilot.microsoft.com", "copilot.cloud.microsoft", "sydney.bing.com", "copilot.bing.com"), "Co",
            "https://copilot.microsoft.com", listOf("com.microsoft.copilot")),
        AiService("github_copilot", "GitHub Copilot", "GitHub", listOf("githubcopilot.com", "copilot-proxy.githubusercontent.com",
            "copilot-telemetry.githubusercontent.com"), "GH"),
        AiService("perplexity", "Perplexity", "Perplexity", listOf("perplexity.ai", "pplx.ai"), "P", "https://www.perplexity.ai", listOf("ai.perplexity.app.android")),
        AiService("deepseek", "DeepSeek", "DeepSeek", listOf("deepseek.com"), "DS", "https://chat.deepseek.com", listOf("com.deepseek.chat")),
        AiService("mistral", "Le Chat", "Mistral", listOf("mistral.ai"), "M", "https://chat.mistral.ai", listOf("ai.mistral.chat")),
        AiService("meta", "Meta AI", "Meta", listOf("meta.ai"), "M", "https://www.meta.ai"),
        AiService("xai", "Grok", "xAI", listOf("x.ai", "grok.com"), "Gk", "https://grok.com", listOf("ai.x.grok")),
        AiService("characterai", "Character.ai", "Character.ai", listOf("character.ai", "c.ai"), "c.ai", "https://character.ai", listOf("ai.character.app")),
        AiService("poe", "Poe", "Quora", listOf("poe.com", "poecdn.net"), "Po", "https://poe.com"),
        AiService("huggingface", "Hugging Face", "Hugging Face", listOf("huggingface.co", "hf.co", "hf.space"), "HF", "https://huggingface.co/chat"),
        AiService("cohere", "Cohere", "Cohere", listOf("cohere.com", "cohere.ai"), "Ch"),
        AiService("groq", "Groq", "Groq", listOf("groq.com"), "Gq"),
        AiService("together", "Together AI", "Together", listOf("together.ai", "together.xyz"), "T"),
        AiService("openrouter", "OpenRouter", "OpenRouter", listOf("openrouter.ai"), "OR"),
        AiService("replicate", "Replicate", "Replicate", listOf("replicate.com", "replicate.delivery"), "R"),
        AiService("pi", "Pi", "Inflection", listOf("pi.ai", "inflection.ai"), "Pi", "https://pi.ai"),
        AiService("you", "You.com", "You.com", listOf("you.com"), "Y"),
        AiService("qwen", "Qwen", "Alibaba", listOf("qwen.ai", "qwenlm.ai", "dashscope.aliyuncs.com", "tongyi.aliyun.com"), "Qw"),
        AiService("kimi", "Kimi", "Moonshot", listOf("kimi.com", "kimi.ai", "moonshot.cn", "moonshot.ai"), "K"),
        AiService("elevenlabs", "ElevenLabs", "ElevenLabs", listOf("elevenlabs.io"), "11"),
        AiService("midjourney", "Midjourney", "Midjourney", listOf("midjourney.com"), "Mj"),
        AiService("cursor", "Cursor", "Anysphere", listOf("cursor.sh", "cursor.com"), "Cu"),
        AiService("bedrock", "Amazon Bedrock", "Amazon", emptyList(), "Br",
            patterns = listOf(Regex("""^bedrock(?:-runtime|-agent-runtime)?(?:-fips)?\.[a-z0-9-]+\.amazonaws\.com$"""))),
    )

    private val byId = all.associateBy { it.id }
    private val byDomain: Map<String, AiService> = buildMap { all.forEach { s -> s.domains.forEach { put(it, s) } } }
    private val byApp: Map<String, AiService> = buildMap { all.forEach { s -> s.apps.forEach { put(it, s) } } }

    operator fun get(id: String): AiService? = byId[id]

    /** The service a DNS name belongs to, or null. Case and a trailing dot are ignored. */
    fun match(name: String): AiService? = matchDomain(name)?.first

    /** The service and the listed domain that matched. */
    fun matchDomain(name: String): Pair<AiService, String>? {
        var h = name.trim().lowercase().trimEnd('.')
        if (h.isEmpty() || !h.contains('.')) return null
        // Walk up the labels: a.b.chatgpt.com, b.chatgpt.com, chatgpt.com. The first (longest) hit wins.
        while (true) {
            byDomain[h]?.let { return it to h }
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) break
            h = h.substring(dot + 1)
        }
        val full = name.trim().lowercase().trimEnd('.')
        all.firstOrNull { s -> s.patterns.any { it.matches(full) } }?.let { return it to full }
        return null
    }

    /** The AI service whose Android app this is, if any. */
    fun forPackage(pkg: String): AiService? = byApp[pkg]

    /** Every AI app package, for the manifest's queries and the "open in" buttons. */
    val appPackages: List<String> get() = all.flatMap { it.apps }
}
