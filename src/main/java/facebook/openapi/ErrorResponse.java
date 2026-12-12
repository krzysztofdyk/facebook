package facebook.openapi;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documents an error that an operation may answer with. It changes nothing in the behaviour. Errors
 * common to many operations (401, 403, 500, wrong format) are added by OpenApiConfiguration.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ErrorResponse.List.class)
public @interface ErrorResponse {

    int code();

    String message();

    /** Name of the wrong field, when the response also has "errors". */
    String field() default "";

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @interface List {
        ErrorResponse[] value();
    }
}
