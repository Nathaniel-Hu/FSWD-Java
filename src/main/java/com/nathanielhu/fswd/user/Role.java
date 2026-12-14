package com.nathanielhu.fswd.user;

/** What a user may do. Spring Security sees these as ROLE_ADMIN and ROLE_USER. */
public enum Role {

    /** Manages scriptures and blog posts, and can delete any comment. */
    ADMIN,

    /** Can comment on blog posts, and delete their own comments. */
    USER
}
