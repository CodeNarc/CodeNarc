/*
 * Copyright 2010 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.codenarc.report

import groovy.text.SimpleTemplateEngine
import groovy.text.TemplateEngine
import org.codenarc.AnalysisContext
import org.codenarc.results.FileResults
import org.codenarc.results.Results
import org.codenarc.rule.Rule
import org.codenarc.util.AstUtil
import org.codenarc.util.CodeNarcVersion
import org.slf4j.Logger
import org.slf4j.LoggerFactory

import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Abstract superclass for ReportWriter implementation classes.
 * <p/>
 * Subclasses must implement the <code>writeReport(ResultsNode, MetricSet, Writer)</code> method
 * and define a <code>defaultOutputFile</code> property.`
 *
 * @author Chris Mair
 */
abstract class AbstractReportWriter implements ReportWriter {

    protected static final String BASE_MESSAGES_BUNDLE = 'codenarc-base-messages'
    protected static final String CUSTOM_MESSAGES_BUNDLE = 'codenarc-messages'
    protected static final String CODENARC_URL = 'https://codenarc.org'

    protected static final String SOURCE_DATE_EPOCH = 'SOURCE_DATE_EPOCH'

    // 9999-12-31T23:59:59Z. Anything larger is not a plausible report time; most likely it is in milliseconds
    private static final BigInteger MAX_EPOCH_SECONDS = 253402300799

    private static final Logger LOG = LoggerFactory.getLogger(AbstractReportWriter)

    String outputFile
    Object writeToStandardOut

    /**
     * Optional fixed time to show in the report, for reproducible output. Either an ISO-8601 date-time
     * with a zone offset (e.g. "2026-10-18T17:53:09Z" or "2026-10-18T13:53:09-04:00"), or the number of
     * seconds since the epoch (e.g. "1792345989"). If not set, then use the value of the SOURCE_DATE_EPOCH
     * environment variable (seconds since the epoch), if that is set. Otherwise, use the current time.
     */
    String reportTimestamp

    protected Closure getTimestamp = { new Date() }

    // Allow tests to override this
    protected Closure getSourceDateEpoch = { System.getenv(SOURCE_DATE_EPOCH) }

    protected String customMessagesBundleName = CUSTOM_MESSAGES_BUNDLE
    protected ResourceBundle resourceBundle
    private ResourceBundle customMessagesResourceBundle
    private final TemplateEngine templateEngine = new SimpleTemplateEngine()

    // Allow tests to override this
    protected Closure initializeResourceBundle = { initializeDefaultResourceBundle() }

    /**
     * Set the fixed report time. Validate it here, so that an invalid value fails before the analysis runs.
     * @throws IllegalArgumentException - if the value is not null and is not a valid timestamp
     */
    void setReportTimestamp(String reportTimestamp) {
        if (reportTimestamp != null) {
            parseReportTimestamp(reportTimestamp)
        }
        this.reportTimestamp = reportTimestamp
    }

    abstract void writeReport(Writer writer, AnalysisContext analysisContext, Results results)

    /**
     * Write out a report for the specified analysis results
     * @param analysisContext - the AnalysisContext containing the analysis configuration information
     * @param results - the analysis results
     */
    @Override
    void writeReport(AnalysisContext analysisContext, Results results) {
        assert analysisContext
        assert results

        if (isWriteToStandardOut()) {
            writeReportToStandardOut(analysisContext, results)
        }
        else {
            writeReportToFile(analysisContext, results)
        }
    }

    boolean isWriteToStandardOut() {
        writeToStandardOut == true || writeToStandardOut == 'true'
    }

    private void writeReportToStandardOut(AnalysisContext analysisContext, Results results) {
        def writer = new OutputStreamWriter(System.out)
        writeReport(writer, analysisContext, results)
    }

    private void writeReportToFile(AnalysisContext analysisContext, Results results) {
        def outputFilename = outputFile ?: getProperty('defaultOutputFile')
        def outputFile = new File(outputFilename)
        outputFile.getParentFile()?.mkdirs()
        outputFile.withWriter { writer ->
            writeReport(writer, analysisContext, results)
        }
        LOG.info("Report file [$outputFilename] created.")
    }

    protected void initializeDefaultResourceBundle() {
        def baseBundle = ResourceBundle.getBundle(BASE_MESSAGES_BUNDLE)
        resourceBundle = baseBundle

        try {
            customMessagesResourceBundle = ResourceBundle.getBundle(customMessagesBundleName)
            LOG.info("Using custom message bundle [$customMessagesBundleName]")
        }
        catch (MissingResourceException) {
            LOG.debug("No custom message bundle found for [$customMessagesBundleName]. Using default messages.")
        }
    }

    protected String getHtmlDescriptionForRule(Rule rule) {
        def rawMessageText = getDescriptionProperty(rule) ?: getHtmlRuleDescription(rule) ?: getRuleDescriptionOrDefaultMessage(rule)
        return substituteMessageParametersIfPresent(rule, rawMessageText)
    }

    protected String getDescriptionForRule(Rule rule) {
        def rawMessageText = getDescriptionProperty(rule) ?: getRuleDescriptionOrDefaultMessage(rule)
        return substituteMessageParametersIfPresent(rule, rawMessageText)
    }

    private String substituteMessageParametersIfPresent(Rule rule, String rawMessageText) {
        if (rawMessageText.contains('${')) {
            def template = templateEngine.createTemplate(rawMessageText)
            def binding = [rule:rule]
            return template.make(binding)
    }
        rawMessageText
}

    private String getHtmlRuleDescription(Rule rule) {
        def resourceKey = rule.name + '.description.html'
        getResourceBundleString(resourceKey, null, false)
    }

    private String getRuleDescriptionOrDefaultMessage(Rule rule) {
        def resourceKey = rule.name + '.description'
        getResourceBundleString(resourceKey, "No description provided for rule named [$rule.name]")
    }

    private String getDescriptionProperty(Rule rule) {
        AstUtil.respondsTo(rule, 'getDescription') ? rule.description : null
    }

    protected String getResourceBundleString(String resourceKey, String defaultString='?', boolean logWarning=true) {
        def string = defaultString

        if (customMessagesResourceBundle) {
            try {
                return customMessagesResourceBundle.getString(resourceKey)
            } catch (MissingResourceException ignore) {
                // Not present in custom messages
            }
        }

        try {
            string = resourceBundle.getString(resourceKey)
        } catch (MissingResourceException ignore) {
            if (logWarning) {
                LOG.warn("No string found for resourceKey=[$resourceKey]")
            }
        }
        return string
    }

    /**
     * Return the report time as a String. A fixed time (see <code>reportTimestamp</code>) is formatted as ISO-8601 in UTC,
     * so that it does not depend on the locale, time zone or JDK. Otherwise, the current time is formatted for the default locale.
     */
    protected String getFormattedTimestamp() {
        Instant fixedTimestamp = getFixedTimestamp()
        if (fixedTimestamp != null) {
            return fixedTimestamp.toString()
        }
        def dateFormat = java.text.DateFormat.getDateTimeInstance()
        dateFormat.format(getTimestamp())
    }

    private Instant getFixedTimestamp() {
        if (reportTimestamp != null) {
            return parseReportTimestamp(reportTimestamp)
        }
        String sourceDateEpoch = getSourceDateEpoch()
        return sourceDateEpoch ? parseEpochSeconds(SOURCE_DATE_EPOCH, sourceDateEpoch.trim()) : null
    }

    private static Instant parseReportTimestamp(String value) {
        String trimmed = value.trim()
        if (trimmed ==~ /\d+/) {
            return parseEpochSeconds('reportTimestamp', trimmed)
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant()
        }
        catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid reportTimestamp value: [$value]. It must be an ISO-8601 date-time " +
                'with a zone offset (e.g. "2026-10-18T17:53:09Z") or the number of seconds since the epoch (e.g. "1792345989")', e)
        }
    }

    private static Instant parseEpochSeconds(String name, String value) {
        if (!(value ==~ /\d+/) || new BigInteger(value) > MAX_EPOCH_SECONDS) {
            throw new IllegalArgumentException("Invalid $name value: [$value]. It must be the number of seconds " +
                '(not milliseconds) since the epoch (e.g. "1792345989")')
        }
        return Instant.ofEpochSecond(value.toLong())
    }

    protected List<FileResults> getFileResults(Results results) {
        results.isFile() ? [results] : results.children.collectMany { getFileResults(it) }
    }

    protected List getSortedRules(AnalysisContext analysisContext) {
        def rules = analysisContext.ruleSet.rules.findAll { rule -> isEnabled(rule) }
        rules.toList().sort { rule -> rule.name }
    }

    protected boolean isEnabled(Rule rule) {
        (!AstUtil.respondsTo(rule, 'isEnabled') || rule.enabled)
    }

    protected String getCodeNarcVersion() {
        return CodeNarcVersion.getVersion()
    }

}
