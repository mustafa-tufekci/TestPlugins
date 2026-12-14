version = 8

cloudstream {
    authors     = listOf("Panates")
    language    = "tr"
    description = "Anizium anime film ve dizileri izleme eklentisi."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1
    tvTypes = listOf("Anime", "Movie")
    iconUrl = "https://www.google.com/s2/favicons?domain=anizium.co&sz=%size%"
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.0")
}
