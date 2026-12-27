package coffee.app.ui.mug

import java.time.LocalDate

/** What the mug says, another one every day. */
internal val SAYINGS = listOf(
    "One coffee a day keeps the sadness away", "Rise and grind!", "But first, coffee", "Perk up, it’s a new day",
    "You mocha me very happy", "Don’t worry, brew happy", "Life happens, coffee helps", "A yawn is a silent scream for coffee",
    "Take life one sip at a time", "Better latte than never", "Wake up and smell the coffee", "Hug in a mug, coming up",
    "Good things come to those who brew", "Stay grounded", "Keep calm and pour over", "I like you a latte",
    "Every bean counts", "Today’s forecast: 100% chance of coffee", "Sip, sip, hooray!", "Slow down and let it bloom",
    "Espresso yourself", "Bean thinking of you", "Where there’s a mug, there’s a way", "Coffee first, schemes later",
    "A good day starts with a good pour", "Chin up, cup up", "Fuelled by beans and good vibes", "Warm hands, happy heart",
    "May your coffee be strong and your Monday short", "You’re brew-tiful", "Pour your heart into it", "No bean left behind",
    "Happiness is freshly ground", "Let’s brew this!", "Drip, drip, hooray!", "Sleep is just a coffee break from coffee",
    "Spill the beans, how are you?", "All you need is love and coffee", "Kindness is always on the menu", "A sip a day chases the grumps away",
    "Cheer up, buttercup, drink up", "Life begins after coffee", "Today is full of beans", "Big dreams, small cups",
    "Top it up and carry on", "Out of bed, into the mug", "Smile, there’s coffee", "Bloom where you’re poured",
    "Not a morning person? I’ve got you", "You’re my cup of coffee", "Wind down, warm up", "Trust the drip",
    "Coffee: because sunrise is early", "Save water, drink coffee", "Sweet dreams are made of beans", "Tough day? Tougher coffee",
    "Great minds drink alike", "Stir up something nice today", "Another day, another V60", "Home is where the mug is",
)
internal fun saying(day: LocalDate) = SAYINGS[Math.floorMod(day.toEpochDay(), SAYINGS.size.toLong()).toInt()]
