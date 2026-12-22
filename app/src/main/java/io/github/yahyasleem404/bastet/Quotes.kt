package io.github.yahyasleem404.bastet

import java.time.LocalDate

private val quotes = listOf(
    "Without music, life would be a mistake." to "Friedrich Nietzsche",
    "If I have seen further it is by standing on the shoulders of giants." to "Isaac Newton",
    "If music be the food of love, play on." to "William Shakespeare",
    "Ignorance more frequently begets confidence than does knowledge." to "Charles Darwin",
    "We suffer more often in imagination than in reality." to "Seneca",
    "Chance favours only the prepared mind." to "Louis Pasteur",
    "Heard melodies are sweet, but those unheard are sweeter." to "John Keats",
    "The Analytical Engine weaves algebraical patterns just as the Jacquard loom weaves flowers and leaves." to "Ada Lovelace",
    "We can only see a short distance ahead, but we can see plenty there that needs to be done." to "Alan Turing",
    "Music is well said to be the speech of angels." to "Thomas Carlyle",
    "I am large, I contain multitudes." to "Walt Whitman",
    "Music has charms to soothe a savage breast." to "William Congreve",
)

/** One quote a day, in turn. */
fun quoteOfTheDay(): Pair<String, String> = quotes[(LocalDate.now().toEpochDay() % quotes.size).toInt()]
