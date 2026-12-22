package ru.atlas.one;

/** Control flow never depends on the localized display text. */
final class RuleResult {
    enum Status { SUCCESS, SKIPPED, ERROR, CANCELLED }
    final Status status;
    final String message;
    final Section open;
    RuleResult(Status status,String message,Section open){
        this.status=status;this.message=message;this.open=open;
    }
    static RuleResult success(String message){return new RuleResult(Status.SUCCESS,message,null);}
    static RuleResult error(String message){return new RuleResult(Status.ERROR,message,null);}
    static RuleResult skip(String message){return new RuleResult(Status.SKIPPED,message,null);}
    static RuleResult cancelled(){return new RuleResult(Status.CANCELLED,"Выполнение отменено",null);}
}
