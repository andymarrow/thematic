package app.thematic.character

/** What each kind of animal likes to eat most. */
object Foods {
    fun favourite(s: Species): Prop = when (s) {
        Species.CAT, Species.PENGUIN, Species.OTTER -> Prop.FISH
        Species.BUNNY, Species.HAMSTER -> Prop.CARROT
        Species.BEAR, Species.DOG -> Prop.COOKIE
        Species.FROG, Species.AXOLOTL, Species.CAPYBARA, Species.RED_PANDA -> Prop.STRAWBERRY
        Species.DINO, Species.FOX -> Prop.ONIGIRI
        else -> Prop.ICECREAM
    }
}
