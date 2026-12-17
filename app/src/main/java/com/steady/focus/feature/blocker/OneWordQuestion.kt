package com.steady.focus.feature.blocker

import kotlinx.serialization.Serializable

@Serializable
data class OneWordQuestion(
    val question: String,
    val answer: String,
    val acceptedAnswers: List<String> = emptyList(),
    val memorizeLine: String,
    val roastLine: String
) {
    fun isCorrectAnswer(userInput: String): Boolean {
        val normalizedInput = normalize(userInput)
        if (normalizedInput.isEmpty()) return false
        val validAnswers = (listOf(answer) + acceptedAnswers)
            .map(::normalize)
            .filter { it.isNotEmpty() }
        return normalizedInput in validAnswers
    }

    private fun normalize(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('.', '!', '?', ',', ';', ':')
    }
}

object OfflineQuestionBank {

    private val bank: List<Pair<List<String>, OneWordQuestion>> = listOf(
        listOf("physics", "science", "optics", "mechanics") to OneWordQuestion(
            question = "What is the SI unit of electrical resistance?",
            answer = "Ohm",
            acceptedAnswers = listOf("ohms", "Ω"),
            memorizeLine = "Electrical resistance is measured in Ohms (Ω), named after Georg Simon Ohm.",
            roastLine = "Entha bro, Ohm polum ariyille? Reels kandirunnaal current adikkum!"
        ),
        listOf("physics", "science", "force", "motion") to OneWordQuestion(
            question = "What is the SI unit of force?",
            answer = "Newton",
            acceptedAnswers = listOf("newtons", "N"),
            memorizeLine = "Force is measured in Newtons (N), where 1 N = 1 kg·m/s².",
            roastLine = "Newton thalayil apple veenappo polum ithra shock aayittilla!"
        ),
        listOf("physics", "science", "energy", "work") to OneWordQuestion(
            question = "What is the SI unit of energy?",
            answer = "Joule",
            acceptedAnswers = listOf("joules", "J"),
            memorizeLine = "Energy and work are both measured in Joules (J).",
            roastLine = "Focus kalayathe padikkeda, Joule ennu ezhuthaan ithra paado?"
        ),
        listOf("chemistry", "science", "organic", "periodic") to OneWordQuestion(
            question = "What is the chemical symbol for Sodium?",
            answer = "Na",
            acceptedAnswers = listOf("natrium"),
            memorizeLine = "Sodium's symbol Na comes from its Latin name Natrium.",
            roastLine = "Na ennu polum ariyille? Phone maatti vech chemistry book thurakk!"
        ),
        listOf("chemistry", "science", "periodic", "gas") to OneWordQuestion(
            question = "Which element has atomic number 6?",
            answer = "Carbon",
            acceptedAnswers = listOf("C"),
            memorizeLine = "Carbon (C) has atomic number 6 and forms the backbone of organic chemistry.",
            roastLine = "Carbon polum thettichallo! Scroll cheyth brain carbon copy aayo?"
        ),
        listOf("chemistry", "science", "acid", "base") to OneWordQuestion(
            question = "What is the pH value of pure neutral water at 25°C?",
            answer = "7",
            acceptedAnswers = listOf("seven"),
            memorizeLine = "Pure water at 25°C is neutral with a pH of 7.",
            roastLine = "pH 7 polum maranno? Ninte focus level zero aanallo!"
        ),
        listOf("biology", "science", "cell", "neet") to OneWordQuestion(
            question = "Which organelle is called the powerhouse of the cell?",
            answer = "Mitochondria",
            acceptedAnswers = listOf("mitochondrion"),
            memorizeLine = "Mitochondria generate most of the cell's ATP energy.",
            roastLine = "7th class muthal padikkunna Mitochondria polum thettiyaalo bro!"
        ),
        listOf("biology", "science", "genetics", "dna") to OneWordQuestion(
            question = "In DNA, Adenine pairs with which nitrogenous base?",
            answer = "Thymine",
            acceptedAnswers = listOf("T"),
            memorizeLine = "In DNA base pairing, Adenine (A) pairs with Thymine (T), and Guanine pairs with Cytosine.",
            roastLine = "A-T pairing polum maranno? Insta feed-il Thymine illa mone!"
        ),
        listOf("math", "maths", "calculus", "algebra") to OneWordQuestion(
            question = "What is the derivative of sin(x) with respect to x?",
            answer = "cos(x)",
            acceptedAnswers = listOf("cosx", "cos x"),
            memorizeLine = "d/dx [sin(x)] = cos(x), while d/dx [cos(x)] = -sin(x).",
            roastLine = "sin(x)-nte derivative polum ariyille? App open cheyyaan varunnathinu munne padikk!"
        ),
        listOf("math", "maths", "geometry", "trigonometry") to OneWordQuestion(
            question = "What is the value of sin(90°)?",
            answer = "1",
            acceptedAnswers = listOf("one"),
            memorizeLine = "sin(90°) equals 1, and cos(90°) equals 0.",
            roastLine = "sin(90) = 1 polum thettichu! Enthina ee phone thottathu?"
        ),
        listOf("cs", "code", "programming", "dsa", "algorithm", "computer") to OneWordQuestion(
            question = "What is the time complexity of binary search on a sorted array?",
            answer = "O(log n)",
            acceptedAnswers = listOf("log n", "logn", "ologn"),
            memorizeLine = "Binary search halves the search space each step, giving O(log n) time complexity.",
            roastLine = "Binary search polum ariyille? Distraction-u O(n²) time waste cheyyalle!"
        ),
        listOf("cs", "code", "programming", "data", "dsa") to OneWordQuestion(
            question = "Which data structure follows the LIFO (Last In, First Out) principle?",
            answer = "Stack",
            acceptedAnswers = listOf("stacks"),
            memorizeLine = "A Stack follows LIFO (Last In, First Out), whereas a Queue follows FIFO.",
            roastLine = "Stack polum maranno? Ninte distraction stack overflow aayi!"
        ),
        listOf("cs", "network", "web", "http", "internet") to OneWordQuestion(
            question = "Which HTTP status code means 'Not Found'?",
            answer = "404",
            acceptedAnswers = listOf(),
            memorizeLine = "HTTP 404 indicates that the requested resource could not be found on the server.",
            roastLine = "404: Focus Not Found! Nee first ithu 10 thavana ezhuth!"
        ),
        listOf("history", "gk", "india", "polity") to OneWordQuestion(
            question = "Who is known as the Father of the Indian Constitution?",
            answer = "Ambedkar",
            acceptedAnswers = listOf("b r ambedkar", "dr b r ambedkar", "dr ambedkar", "bhimrao ambedkar"),
            memorizeLine = "Dr. B. R. Ambedkar chaired the Drafting Committee of the Indian Constitution.",
            roastLine = "Basics polum ariyille? Phone adachu vechu onnu vaayikk!"
        )
    )

    fun nextFallback(topic: String, excludeQuestions: Set<String> = emptySet()): OneWordQuestion {
        val lowerTopic = topic.trim().lowercase()
        val available = bank.filter { (_, q) -> q.question !in excludeQuestions }
            .ifEmpty { bank }

        val topicMatched = if (lowerTopic.isNotBlank()) {
            available.filter { (tags, _) ->
                tags.any { tag -> lowerTopic.contains(tag) }
            }
        } else {
            emptyList()
        }

        val pool = topicMatched.ifEmpty { available }
        return pool.random().second
    }
}
