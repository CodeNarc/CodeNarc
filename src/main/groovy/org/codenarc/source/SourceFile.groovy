/*
 * Copyright 2008 the original author or authors.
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
package org.codenarc.source

import org.codenarc.analyzer.SuppressionAnalyzer

/**
 * The SourceCode implementation for a single file.
 * Note that the path is normalized: file separator chars are normalized to standard '/'.
 *
 * @author Chris Mair
  */
class SourceFile extends AbstractSourceCode {

    private final File file
    private final String path
    private String text

    /**
     * Construct a new instance for the file at the specified path
     * @param file - the file; must not be null
     */
    SourceFile(File file) {
        assert file != null     // Not just "assert file": as of Groovy 5, a File that does not exist evaluates to false
        this.file = file
        this.path = normalizePath(file.path)
        this.suppressionAnalyzer = new SuppressionAnalyzer(this)
    }

    /**
     * @return the filename for this source file, excluding path
     */
    @Override
    String getName() {
        file.name
    }

    /**
     * @return the normalized path for this source file, including filename
     */
    @Override
    String getPath() {
        path
    }

    /**
     * @return the full text of the source code
     */
    @Override
    String getText() {
        if (text == null) {
            text = file.text
        }
        text
    }

    @Override
    String toString() {
        "SourceFile[$file.absolutePath]"
    }

}
