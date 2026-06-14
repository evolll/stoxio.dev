plugins {
    id("stoxio.java-conventions")
    kotlin("plugin.jpa")
    kotlin("plugin.allopen")
    kotlin("plugin.noarg")
}

noArg {
    invokeInitializers = true
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.Embeddable")
    annotation("jakarta.persistence.MappedSuperclass")
}

allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.Embeddable")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("com.lamprism.stoxio.common.data.Dao")
    annotation("org.springframework.data.repository.NoRepositoryBean")
}

val hibernateVersion = dependencyManagement.importedProperties["hibernate.version"]

dependencies {
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    kapt("org.hibernate:hibernate-jpamodelgen:$hibernateVersion")
}
