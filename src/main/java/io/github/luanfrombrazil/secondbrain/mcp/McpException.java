package io.github.luanfrombrazil.secondbrain.mcp;

/** A tool that could not do what was asked, with the reason the AI reads. */
public final class McpException extends RuntimeException {

    public McpException(String message) {
        super(message);
    }
}
