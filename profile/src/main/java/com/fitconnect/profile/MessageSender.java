package com.fitconnect.profile;

/** How a message reaches a member. Email today; SMS would be a second implementation. */
public interface MessageSender {

    /** False until the sender has been given its settings. */
    boolean ready();

    /** Sends one message. A failure is logged, not thrown, because it runs in the background. */
    void send(String to, String subject, String text);
}
