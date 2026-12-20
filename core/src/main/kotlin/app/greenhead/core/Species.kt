package app.greenhead.core

import java.time.LocalDate

enum class SpeciesGroup { DABBLER, DIVER, SEA_DUCK, GOOSE, OTHER }

data class Species(val name: String, val group: SpeciesGroup)

object SpeciesCatalog {
    val all: List<Species> = listOf(
        Species("Mallard", SpeciesGroup.DABBLER),
        Species("American Black Duck", SpeciesGroup.DABBLER),
        Species("Mottled Duck", SpeciesGroup.DABBLER),
        Species("Gadwall", SpeciesGroup.DABBLER),
        Species("American Wigeon", SpeciesGroup.DABBLER),
        Species("Northern Pintail", SpeciesGroup.DABBLER),
        Species("Northern Shoveler", SpeciesGroup.DABBLER),
        Species("Blue-winged Teal", SpeciesGroup.DABBLER),
        Species("Green-winged Teal", SpeciesGroup.DABBLER),
        Species("Cinnamon Teal", SpeciesGroup.DABBLER),
        Species("Wood Duck", SpeciesGroup.DABBLER),
        Species("Canvasback", SpeciesGroup.DIVER),
        Species("Redhead", SpeciesGroup.DIVER),
        Species("Ring-necked Duck", SpeciesGroup.DIVER),
        Species("Greater Scaup", SpeciesGroup.DIVER),
        Species("Lesser Scaup", SpeciesGroup.DIVER),
        Species("Bufflehead", SpeciesGroup.DIVER),
        Species("Common Goldeneye", SpeciesGroup.DIVER),
        Species("Ruddy Duck", SpeciesGroup.DIVER),
        Species("Hooded Merganser", SpeciesGroup.DIVER),
        Species("Common Merganser", SpeciesGroup.DIVER),
        Species("Red-breasted Merganser", SpeciesGroup.DIVER),
        Species("Long-tailed Duck", SpeciesGroup.SEA_DUCK),
        Species("Surf Scoter", SpeciesGroup.SEA_DUCK),
        Species("White-winged Scoter", SpeciesGroup.SEA_DUCK),
        Species("Black Scoter", SpeciesGroup.SEA_DUCK),
        Species("Common Eider", SpeciesGroup.SEA_DUCK),
        Species("Canada Goose", SpeciesGroup.GOOSE),
        Species("Cackling Goose", SpeciesGroup.GOOSE),
        Species("Greater White-fronted Goose", SpeciesGroup.GOOSE),
        Species("Snow Goose", SpeciesGroup.GOOSE),
        Species("Ross's Goose", SpeciesGroup.GOOSE),
        Species("Brant", SpeciesGroup.GOOSE),
        Species("American Coot", SpeciesGroup.OTHER),
    )

    /** Waterfowl seasons straddle New Year, so a season is labelled like "2026-27" starting in August. */
    fun seasonLabel(date: LocalDate): String {
        val startYear = if (date.monthValue >= 8) date.year else date.year - 1
        return "%d-%02d".format(startYear, (startYear + 1) % 100)
    }
}
