package com.cryptocarver.ui;

/** What the banner of the shell says, for the tests of a page that could not give a result. */
final class ShownError {
    private ShownError() { }

    /** The reason on screen, or an empty text when there is none. */
    static String in(ModernMainController shell) throws Exception {
        var field = ModernMainController.class.getDeclaredField("inlineErrorPresenter");
        field.setAccessible(true);
        UserFacingError error = ((InlineErrorPresenter) field.get(shell)).getCurrentError();
        return error == null ? "" : error.detail();
    }

    /** {@code expected} when that is the message on screen, however the banner words it; what it says otherwise. */
    static String in(ModernMainController shell, String expected) throws Exception {
        String shown = in(shell);
        return shown.equals(InlineValidationSupport.sentence(expected)) ? expected : shown;
    }
}
