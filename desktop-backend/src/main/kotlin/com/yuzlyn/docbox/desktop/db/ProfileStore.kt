package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.profile.ProfileData

/** `profile` 单行表。 */
class ProfileStore(private val database: Database) {

    fun load(): ProfileData =
        database.withConnection { connection ->
            connection.createStatement().use { statement ->
                statement
                    .executeQuery(
                        "SELECT nickname, email, github, avatar_path FROM profile WHERE id = 1"
                    )
                    .use { rs ->
                        require(rs.next()) { "profile 缺少 id=1 的行" }
                        ProfileData(
                            nickname = rs.getString("nickname"),
                            email = rs.getString("email"),
                            github = rs.getString("github"),
                            avatarPath = rs.getString("avatar_path"),
                        )
                    }
            }
        }

    fun update(transform: (ProfileData) -> ProfileData): ProfileData =
        database.transaction { connection ->
            val next = transform(load())
            connection
                .prepareStatement(
                    "UPDATE profile SET nickname = ?, email = ?, github = ?, avatar_path = ? WHERE id = 1"
                )
                .use { ps ->
                    ps.setString(1, next.nickname)
                    ps.setString(2, next.email)
                    ps.setString(3, next.github)
                    ps.setString(4, next.avatarPath)
                    ps.executeUpdate()
                }
            next
        }
}
