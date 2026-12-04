---
title: Using the XML Schema Changes 2.1.0
author: 
  - Vincent Siveton
date: 2009-10-02
---

<!--
Licensed to the Apache Software Foundation (ASF) under one
or more contributor license agreements.  See the NOTICE file
distributed with this work for additional information
regarding copyright ownership.  The ASF licenses this file
to you under the Apache License, Version 2.0 (the
"License"); you may not use this file except in compliance
with the License.  You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing,
software distributed under the License is distributed on an
"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
KIND, either express or implied.  See the License for the
specific language governing permissions and limitations
under the License.
-->

# Using the XML Schema Changes 2.1.0

The current version of the `changes.xml` schema is 2.1.0, which adds the optional `scope` attribute to `action`. The
XSD is published at <https://maven.apache.org/xsd/changes-2.1.0.xsd>, and a copy is part of this site:
[changes-2.1.0.xsd](./xsd/changes-2.1.0.xsd). Files that use version 2.0.0
([changes-2.0.0.xsd](./xsd/changes-2.0.0.xsd)) are still read and validated; the `changes-validate` goal picks the schema
from the namespace of the root element (falling back to 2.0.0 if there is none or it is unknown). Set
`changes.xsdVersion` to force a version.

Your favorite IDE probably supports validation and/or syntax highlighting for XML files by using XSD schemas. For this to work you need to specify the schema in your `changes.xml` file:

```xml
<document xmlns="http://maven.apache.org/changes/2.1.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/changes/2.1.0 https://maven.apache.org/xsd/changes-2.1.0.xsd">
...
</document>
```

To validate the file during the build, use the [changes-validate](./changes-validate-mojo.html) goal; see
[Validate Your changes.xml File](./examples/changes-file-validation.html).
