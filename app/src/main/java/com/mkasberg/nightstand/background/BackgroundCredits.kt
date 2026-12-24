package com.mkasberg.nightstand.background

/** An open license a bundled picture is shared under. [url] is shown without the scheme. */
enum class ImageLicense(val label: String, val url: String) {
    CC_BY_2("CC BY 2.0", "creativecommons.org/licenses/by/2.0"),
    CC_BY_SA_2("CC BY-SA 2.0", "creativecommons.org/licenses/by-sa/2.0"),
    CC0("CC0 1.0", "creativecommons.org/publicdomain/zero/1.0"),
    PUBLIC_DOMAIN("Public Domain Mark 1.0", "creativecommons.org/publicdomain/mark/1.0"),
}

/**
 * Credit for one bundled picture, `assets/backgrounds/<name>.jpg` (or `assets/holidays/<name>.jpg`): its [title],
 * its [author] and the page it came from ([source], without the scheme). Keep in step with `backgrounds/CREDITS.md`.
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
    BackgroundCredit("molokai-ocean-sunset", "Molokai Ocean Sunset", "Rose Braverman", ImageLicense.CC_BY_2, "flickr.com/photos/75446397@N08/8106655803"),
    BackgroundCredit("moraine-lake-sunrise", "Moraine Lake Sunrise", "James Wheeler", ImageLicense.CC_BY_SA_2, "flickr.com/photos/24128704@N08/7960461442"),
    BackgroundCredit("rock-shelf-glow", "Glow", "Jason Jacobs (jijake1977)", ImageLicense.CC_BY_2, "flickr.com/photos/141939503@N08/36640219716"),
    BackgroundCredit("starry-dusk", "Sky at Dusk Filled with Stars", "Image Catalog", ImageLicense.CC0, "flickr.com/photos/132795455@N08/22185426583"),
    BackgroundCredit("storm-cloud-sunset", "Storm Cloud Sunset", "Charles Patrick Ewing", ImageLicense.CC_BY_2, "flickr.com/photos/132033298@N04/35961023636"),
)

/** The painting behind each [Holiday], in calendar order. [BackgroundCredit.name] is [Holiday.image]. */
val HOLIDAY_IMAGE_CREDITS: List<BackgroundCredit> = listOf(
    BackgroundCredit("mary-mother-of-god", "Madonna and Child, c. 1742", "Pompeo Batoni", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Wga_Pompeo_Batoni_Madonna_and_Child.jpg"),
    BackgroundCredit("epiphany", "Adoration of the Magi, 1655–60", "Bartolomé Esteban Murillo", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Bartolomé_Esteban_Murillo_-_Adoration_of_the_Magi_-_Google_Art_Project.jpg"),
    BackgroundCredit("joseph", "Saint Joseph with the Infant Jesus, 1620s", "Guido Reni", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Reni_-_St_Joseph_and_Child_Jesus,_circa_1635,_ГЭ-58.jpg"),
    BackgroundCredit("annunciation", "Annunciation, c. 1623", "Orazio Gentileschi", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Orazio_Gentileschi_-_Annunciation.JPG"),
    BackgroundCredit("easter", "Resurrection, after 1665", "Luca Giordano", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Luca_Giordano_-_Resurrection_-_WGA09020.jpg"),
    BackgroundCredit("ascension", "The Ascension, 1636", "Rembrandt", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Rembrandt_van_Rijn_192.jpg"),
    BackgroundCredit("pentecost", "Pentecost, 1732", "Jean II Restout", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Jean_II_Restout_-_Pentecost_-_WGA19318.jpg"),
    BackgroundCredit("trinity", "The Holy Trinity, c. 1659", "Antonio de Pereda", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Antonio_de_Pereda_y_Salgado_-_The_Holy_Trinity_-_WGA17176.jpg"),
    BackgroundCredit("corpus-christi", "The Last Supper, c. 1652", "Philippe de Champaigne", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Philippe_de_Champaigne_-_The_Last_Supper_-_WGA4710.jpg"),
    BackgroundCredit("sacred-heart", "Sacred Heart of Jesus, after the painting of 1767", "Pompeo Batoni", ImageLicense.CC0, "commons.wikimedia.org/wiki/File:SacredHeartBatoni.jpg"),
    BackgroundCredit("john-the-baptist", "Birth of Saint John the Baptist, c. 1635", "Artemisia Gentileschi", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Nacimiento_de_San_Juan_Bautista_(Artemisia_Gentileschi).jpg"),
    BackgroundCredit("peter-and-paul", "Saints Peter and Paul, c. 1605", "Guido Reni", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Guido_Reni_044.jpg"),
    BackgroundCredit("assumption", "Assumption of the Virgin, 1623", "Guercino", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Guercino_-_Assumption_of_Mary_-_Hermitage.jpg"),
    BackgroundCredit("all-saints", "Adoration of the Trinity (Landauer Altar), 1511", "Albrecht Dürer", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Albrecht_Dürer_-_Adoration_of_the_Trinity_(Landauer_Altar)_-_Google_Art_Project.jpg"),
    BackgroundCredit("christ-the-king", "Christ in Glory, 1597–98", "Annibale Carracci", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Annibale_Carracci_-_Christ_in_Glory_-_WGA4411.jpg"),
    BackgroundCredit("immaculate-conception", "The Immaculate Conception, 1665–70", "Bartolomé Esteban Murillo", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Inmaculada_Concepción_(Murillo,_El_Escorial).jpg"),
    BackgroundCredit("christmas", "Adoration of the Shepherds, 1622", "Gerard van Honthorst", ImageLicense.PUBLIC_DOMAIN, "commons.wikimedia.org/wiki/File:Adoration_of_the_shepherds,_by_Gerard_van_Honthorst.jpg"),
)
