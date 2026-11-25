package com.mkasberg.nightstand.background

/** An open license a bundled picture is shared under. [url] is shown without the scheme. */
enum class ImageLicense(val label: String, val url: String) {
    CC_BY_2("CC BY 2.0", "creativecommons.org/licenses/by/2.0"),
    CC_BY_SA_2("CC BY-SA 2.0", "creativecommons.org/licenses/by-sa/2.0"),
    CC0("CC0 1.0", "creativecommons.org/publicdomain/zero/1.0"),
    PUBLIC_DOMAIN("Public Domain Mark 1.0", "creativecommons.org/publicdomain/mark/1.0"),
}

/**
 * Credit for one bundled picture, `assets/backgrounds/<name>.jpg`: the photo's [title], its [author] and the
 * Flickr page it came from ([source], without the scheme). Keep in step with `backgrounds/CREDITS.md`.
 */
data class BackgroundCredit(
    val name: String,
    val title: String,
    val author: String,
    val license: ImageLicense,
    val source: String,
)

/** Every bundled picture with its credit, in name order. The bundled list is derived from this. */
val BUNDLED_BACKGROUND_CREDITS: List<BackgroundCredit> = listOf(
    BackgroundCredit("alpine-ridge-sunset", "Dream", "Emotions-photo.ch (Jérémy Sauterel)", ImageLicense.CC_BY_2, "flickr.com/photos/132848474@N04/29310319794"),
    BackgroundCredit("aurora-valley", "Stop the car.quickly!!!!!!", "Peter Edwards Photography", ImageLicense.CC_BY_2, "flickr.com/photos/90587177@N05/25265247810"),
    BackgroundCredit("belt-of-venus-storm", "Cumulonimbus in the Belt of Venus", "Sjensen~", ImageLicense.CC_BY_2, "flickr.com/photos/132995635@N08/25238217599"),
    BackgroundCredit("kearsarge-pinnacles-stars", "Kearsarge Pinnacles by Moonlight", "Jeff Pang", ImageLicense.CC_BY_2, "flickr.com/photos/29069842@N02/6079752728"),
    BackgroundCredit("lake-mcdonald-alpenglow", "Alpenglow at Lake McDonald", "Glacier National Park", ImageLicense.PUBLIC_DOMAIN, "flickr.com/photos/43288043@N04/23218549341"),
    BackgroundCredit("magic-island-clouds", "Magic Island Sunset 3", "Edmund Garman", ImageLicense.CC_BY_2, "flickr.com/photos/40315625@N08/15928852259"),
    BackgroundCredit("magic-island-sunset", "Magic Island Sunset 4", "Edmund Garman", ImageLicense.CC_BY_2, "flickr.com/photos/40315625@N08/16097375456"),
    BackgroundCredit("magic-island-waves", "Magic Island Waves", "Edmund Garman", ImageLicense.CC_BY_2, "flickr.com/photos/40315625@N08/16169776605"),
    BackgroundCredit("maldives-beach", "Maldives Beach view", "tempoworld.net", ImageLicense.CC_BY_SA_2, "flickr.com/photos/83318973@N00/13525467684"),
    BackgroundCredit("milky-way-reflection-lake", "Milky Way over Reflection Lake", "Lassen Volcanic National Park", ImageLicense.CC_BY_2, "flickr.com/photos/61860846@N05/22014695510"),
    BackgroundCredit("molokai-ocean-sunset", "Molokai Ocean Sunset", "Rose Braverman", ImageLicense.CC_BY_2, "flickr.com/photos/75446397@N08/8106655803"),
    BackgroundCredit("moraine-lake-sunrise", "Moraine Lake Sunrise", "James Wheeler", ImageLicense.CC_BY_SA_2, "flickr.com/photos/24128704@N08/7960461442"),
    BackgroundCredit("rock-shelf-glow", "Glow", "Jason Jacobs (jijake1977)", ImageLicense.CC_BY_2, "flickr.com/photos/141939503@N08/36640219716"),
    BackgroundCredit("starry-dusk", "Sky at Dusk Filled with Stars", "Image Catalog", ImageLicense.CC0, "flickr.com/photos/132795455@N08/22185426583"),
    BackgroundCredit("storm-cloud-sunset", "Storm Cloud Sunset", "Charles Patrick Ewing", ImageLicense.CC_BY_2, "flickr.com/photos/132033298@N04/35961023636"),
)
