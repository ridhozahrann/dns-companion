// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.ui

import org.dnscompanion.app.accounts.domain.AccountError
import org.dnscompanion.app.accounts.domain.AccountFailure
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

internal fun readBoundedUtf8(
    stream: InputStream,
    maxBytes: Int,
): String {
    require(maxBytes > 0) { "maxBytes must be positive" }
    val buffer = ByteArray(8 * 1024)
    val out = ByteArrayOutputStream()
    var total = 0
    stream.use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw AccountFailure(AccountError.API_RESPONSE)
            }
            out.write(buffer, 0, read)
        }
    }
    return out.toByteArray().toString(StandardCharsets.UTF_8)
}
