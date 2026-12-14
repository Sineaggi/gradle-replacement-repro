plugins { `java-library` }
repositories { maven(file("repo")) }
dependencies {
    constraints {
        implementation("org.example:core:1.0")
    }
    implementation("org.example:runtime:1.0")
    implementation("org.legacy:core:1.0")
    modules {
        module("org.example:core") {
            replacedBy("org.legacy:core")
        }
    }
}
