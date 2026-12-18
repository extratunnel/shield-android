// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.defaults

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache

data class Contact(val id: Long, val name: String, val number: String, val photo: Uri?)

/** Names for numbers, for messages and calls. Needs READ_CONTACTS; without it every number is just a number. */
object Contacts {
    private val cache = LruCache<String, Pair<String?, Unit>>(400)

    fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun clear() = cache.evictAll()

    /** The contact's name for [number], or null when it isn't a contact (or we may not look). */
    fun name(c: Context, number: String?): String? {
        if (number.isNullOrBlank() || !allowed(c)) return null
        cache.get(number)?.let { return it.first }
        val name = runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        cache.put(number, name to Unit)
        return name
    }

    fun all(c: Context): List<Contact> {
        if (!allowed(c)) return emptyList()
        val out = LinkedHashMap<String, Contact>()
        runCatching {
            c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
            )?.use { cur ->
                while (cur.moveToNext()) {
                    val name = cur.getString(1) ?: continue
                    val num = cur.getString(2) ?: continue
                    val key = name + "|" + num.filter { it.isDigit() }.takeLast(9)
                    if (key !in out) out[key] = Contact(cur.getLong(0), name, num, cur.getString(3)?.let(Uri::parse))
                }
            }
        }
        return out.values.toList()
    }
}
