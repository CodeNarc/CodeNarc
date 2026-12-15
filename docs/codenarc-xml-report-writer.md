---
layout: default
title: CodeNarc XmlReportWriter
---

# XmlReportWriter

## Description

The `org.codenarc.report.XmlReportWriter` class (type="xml") produces an XML report of the
**CodeNarc** results.

See a [Sample XML Report](./samples/SampleCodeNarcXmlReport.xml). Also see the mrhaki blog post about
[creating custom CodeNarc HTML reports using XSLT](http://mrhaki.blogspot.com/2011/01/groovy-goodness-create-codenarc-reports.html?utm_source=feedburner&utm_medium=feed&utm_campaign=Feed%3A+mrhaki+%28Messages+from+mrhaki%29).

## Option Nested Elements

The **option** element is a child of the **report** element and defines a report-specific option for a report.

`org.codenarc.report.XmlReportWriter` supports the following options:

| Attribute               | Description            | Default             |
|-------------------------|------------------------|---------------------|
| outputFile              | The path and filename for the output report file.              | Value of *defaultOutputFile*  |
| defaultOutputFile       | The path and filename for the output report file if *outputFile* is not specified.      | "CodeNarcXmlReport.xml"  |
| title                   | The title for the output report.                               |                        |
| reportTimestamp         | The fixed time to show in the report, instead of the current time, to make the report reproducible. Either an ISO-8601 date-time with a zone offset (e.g. `2026-10-18T17:53:09Z`) or the number of seconds since the epoch (e.g. `1792345989`). It is shown as ISO-8601, in UTC. | Value of the `SOURCE_DATE_EPOCH` environment variable (seconds since the epoch), if set; otherwise the current time |
| writeToStandardOut      | Set to `true` to write out the report to *stdout* (`System.out`) instead of writing to a file. |  `false` |


## Example

Here is an example Ant XML build file illustrating configuration of
`org.codenarc.report.XmlReportWriter`. Note that the report **type** is specified as **"xml"**.

```
    <taskdef name="codenarc" classname="org.codenarc.ant.CodeNarcTask"/>
    <target name="runCodeNarc">
        <codenarc
                ruleSetFiles="rulesets/basic.xml,rulesets/exceptions.xml,rulesets/imports.xml"
                maxPriority1Violations="0">
    
            <report type="xml">
                <option name="outputFile" value="reports/CodeNarcXmlReport.xml" />
                <option name="title" value="My Sample Code" />
            </report>
    
            <fileset dir="src">
                <include name="**/*.groovy"/>
            </fileset>
        </codenarc>
    </target>
```
