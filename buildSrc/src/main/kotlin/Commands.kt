import org.gradle.api.Project
import java.text.SimpleDateFormat
import java.util.TimeZone
import java.util.Date

fun Project.getCommitCount() = runCommand("git rev-list --count HEAD")

fun Project.getGitSha() = runCommand("git rev-parse --short HEAD")

fun Project.getBuildTime(): String {
    val df = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'")
    df.timeZone = TimeZone.getTimeZone("UTC")
    return df.format(Date())
}

fun Project.runCommand(command: String): String {
    val out = providers.exec {
        commandLine = command.split(" ")
    }
    return out.standardOutput.asText.map { it.trim() }.get()
}
