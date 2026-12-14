/**
 * Scoreline's API: lets another mod add its own stats to the TAB player list.
 * <p>
 * Implement {@link io.github.foursource.scoreline.api.StatProvider} and name the class in {@code META-INF/services/io.github.foursource.scoreline.api.StatProvider}. Scoreline finds it there when a
 * server starts.
 * <ul>
 * <li><b>Experimental until v1.0.</b> Until then, any version may change or remove classes and methods.</li>
 * <li><b>Do not ship this jar.</b> Only compile against it ({@code compileOnly} in Gradle): Scoreline brings the classes itself.</li>
 * <li><b>Use these classes only in the provider</b> and in classes that only the provider uses. Without Scoreline they do not exist, and any other code that uses them fails with a
 * {@link NoClassDefFoundError}.</li>
 * </ul>
 */
package io.github.foursource.scoreline.api;
