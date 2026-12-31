package com.fitconnect.llm;

/** Tidies what a language model wrote before a person sees it. */
public final class ModelText {

    private ModelText() {
    }

    /** Takes out slot numbers and booking codes, which only the tools need, and markdown the pages cannot draw. */
    public static String clean(String reply) {
        return reply.replace("**", "")
                .replaceAll("#\\d+[ \\t]*", "")
                .replaceAll("\\b(?=[0-9a-f]*\\d)[0-9a-f]{8}\\b[ \\t]*[–—:-]?[ \\t]*", "");
    }
}
