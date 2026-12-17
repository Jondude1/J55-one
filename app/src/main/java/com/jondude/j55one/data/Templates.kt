package com.jondude.j55one.data

/** Built-in summary templates. Custom ones live in the Store next to these. */
object Templates {
    const val DEFAULT_ID = "auto"

    val builtIn: List<Template> = listOf(
        Template(
            "auto", "Smart summary", "Picks the best shape for whatever was said",
            "Work out what kind of conversation this was (meeting, call, lecture, chat, voice memo) and write the summary " +
                "that suits it best: a short overview, the main points, decisions, and next steps where there are any.",
        ),
        Template(
            "meeting", "Meeting notes", "Agenda, decisions, action items, owners",
            "Write meeting minutes: purpose, attendees as far as you can tell, topics discussed, decisions made, " +
                "open questions, and action items with an owner and due date when one was said.",
        ),
        Template(
            "one-on-one", "1:1 / check-in", "Updates, blockers, feedback, follow-ups",
            "Summarize a one-on-one: each person's updates, blockers, feedback given or received, agreements, " +
                "and follow-ups for each person.",
        ),
        Template(
            "call", "Phone or support call", "Issue, steps taken, resolution, follow-up",
            "Summarize a support or customer call: who called and why, the problem in their words, product or model " +
                "details mentioned, troubleshooting steps tried, the resolution or next step, and anything promised.",
        ),
        Template(
            "lecture", "Lecture or training", "Key ideas, definitions, examples, study notes",
            "Write study notes: the topic, key ideas in order, definitions, examples given, anything the speaker " +
                "said to remember, and three review questions with answers.",
        ),
        Template(
            "interview", "Interview", "Questions asked, answers, impressions, next steps",
            "Summarize an interview: the role or subject, each question asked with the short answer given, " +
                "strong points, concerns, and next steps or dates mentioned.",
        ),
        Template(
            "ideas", "Idea dump", "Turns rambling thoughts into organized ideas",
            "The speaker was thinking out loud. Pull out every distinct idea, give each a short name, group related " +
                "ideas, note what each would need next, and list anything that sounded like a to-do. Keep their words " +
                "where they're vivid. Don't invent ideas they didn't say.",
        ),
        Template(
            "journal", "Voice journal", "A day's reflection, wins, worries, gratitude",
            "Turn this voice journal into a short journal entry in the first person: what happened, how it felt, " +
                "wins, anything weighing on them, and what they want to do tomorrow. Keep it warm and plain.",
        ),
        Template(
            "dnd", "D&D session recap", "Story so far, NPCs, loot, hooks for next time",
            "This is a tabletop role-playing session. Write a recap: the story beats in order, characters and NPCs " +
                "who appeared, places visited, items or loot gained, combat outcomes, unresolved plot hooks, and a " +
                "'previously on' paragraph the DM can read aloud next session.",
        ),
        Template(
            "sermon", "Talk or sermon", "Main message, scripture or sources, takeaways",
            "Summarize a talk or sermon: the main message, the passages or sources referenced, the points made in " +
                "order, stories used, and practical takeaways.",
        ),
        Template(
            "youth-lesson", "Youth lesson", "Big idea, scripture, discussion, what to try this week",
            "This is a youth group lesson or a talk planning one. Write it up so it can be taught or reviewed: the big idea " +
                "in one sentence, scripture passages read or mentioned, the main points in order, stories or games used, " +
                "questions the students asked and how they were answered, discussion questions for small groups, one thing " +
                "to try this week, and anything to follow up on with a student or a parent.",
        ),
    )

    fun find(id: String, custom: List<Template>): Template =
        (builtIn + custom).firstOrNull { it.id == id } ?: builtIn.first()
}
