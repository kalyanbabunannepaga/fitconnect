package com.fitconnect.profile;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.Base64;
import java.util.Optional;

/** Profile pictures, kept as small JPEG data URLs. */
@Service
public class PhotoService {

    private static final String PREFIX = "data:image/jpeg;base64,";
    private static final int MAX_LENGTH = 150_000;

    private final JdbcClient db;

    public PhotoService(JdbcClient db) {
        this.db = db;
    }

    /**
     * The picture as a data URL, or null if the member has none.
     *
     * @throws ApiException if the account was deleted while its login was still open
     */
    public String find(long accountId) {
        return db.sql("select photo from app_user where id = ?").param(accountId)
                .query((row, number) -> Optional.ofNullable(row.getString(1))).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found")).orElse(null);
    }

    /**
     * Saves the picture, or removes it when null.
     *
     * @throws ApiException if it is anything but a small, real JPEG
     */
    public void save(long accountId, String photo) {
        if (photo != null && !isSmallJpeg(photo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a smaller picture");
        }
        db.sql("update app_user set photo = ? where id = ?").params(photo, accountId).update();
    }

    /** Looks at the first bytes too, because the label in front of them can say anything. */
    private static boolean isSmallJpeg(String photo) {
        if (!photo.startsWith(PREFIX) || photo.length() > MAX_LENGTH) {
            return false;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(photo.substring(PREFIX.length()));
            return bytes.length > 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
