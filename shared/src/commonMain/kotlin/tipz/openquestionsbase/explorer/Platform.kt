package tipz.openquestionsbase.explorer

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform