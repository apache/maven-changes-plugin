/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

def feed = new groovy.xml.XmlSlurper().parse(new File(basedir, 'target/site/changes.rss'))
// changes.xml has no title either, the feed uses the one of the page
assert feed.title == 'Feed Project: Changes Report'
assert new File(basedir, 'target/site/changes.html').text.contains('<title>Changes Report')
assert feed.author.name == 'Feed Project'
assert feed.entry.size() == 1
assert feed.entry.title == '1.0'
// the trailing slash of the project URL is not doubled
assert feed.entry.link.@href == 'https://example.org/project/changes.html#a1.0'
// a release without a date gets the date of the build
def age = java.time.Duration.between(java.time.Instant.parse(feed.entry.updated.text()), java.time.Instant.now())
assert !age.negative && age.toHours() < 1
