/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.test;

import com.marklogic.client.MarkLogicIOException;
import com.marklogic.client.impl.HandleAccessor;
import com.marklogic.client.io.JAXBHandle;
import com.marklogic.client.io.QueryOptionsListHandle;
import com.marklogic.client.io.TuplesHandle;
import com.marklogic.client.io.ValuesHandle;
import com.marklogic.client.io.ValuesListHandle;
import com.marklogic.client.io.marker.AbstractReadHandle;
import com.marklogic.client.test.util.Refers;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlResponseHandleSecurityTest {
  private static final String REST_NS = "http://marklogic.com/rest-api";
  private static final String SEARCH_NS = "http://marklogic.com/appservices/search";

  @Test
  void queryOptionsList() {
    QueryOptionsListHandle handle = new QueryOptionsListHandle();
    String xml = "<query-options xmlns=\"" + REST_NS + "\"><options><name>test</name>" +
      "<uri>/u</uri></options></query-options>";
    verify(handle, "query-options", xml);
    assertEquals("/u", handle.getValuesMap().get("test"));
  }

  @Test
  void tuples() {
    TuplesHandle handle = new TuplesHandle();
    String xml = "<values-response xmlns=\"" + SEARCH_NS + "\" name=\"test\"/>";
    verify(handle, "values-response", xml);
    assertEquals("test", handle.getName());
  }

  @Test
  void values() {
    ValuesHandle handle = new ValuesHandle();
    String xml = "<values-response xmlns=\"" + SEARCH_NS + "\" name=\"test\" type=\"xs:string\"/>";
    verify(handle, "values-response", xml);
    assertEquals("test", handle.getName());
    assertEquals("xs:string", handle.getType());
  }

  @Test
  void valuesList() {
    ValuesListHandle handle = new ValuesListHandle();
    String xml = "<values-list xmlns=\"" + REST_NS + "\"><values><name>test</name>" +
      "<uri>/u</uri></values></values-list>";
    verify(handle, "values-list", xml);
    assertEquals("/u", handle.getValuesMap().get("test"));
  }

  @Test
  void jaxb() throws JAXBException {
    JAXBHandle<Refers> handle = new JAXBHandle<>(JAXBContext.newInstance(Refers.class));
    verify(handle, "refers", "<refers><name>test</name></refers>");
    assertEquals("test", handle.get().name);
  }

  private void verify(AbstractReadHandle handle, String root, String xml) {
    CloseTrackingInputStream valid = new CloseTrackingInputStream(xml);
    HandleAccessor.receiveContent(handle, valid);
    assertTrue(valid.closed, "valid response stream must be closed");

    String doctype = "<!DOCTYPE " + root + " [<!ENTITY x 'EXPANDED'>]>" + xml.replace("test", "&x;");
    CloseTrackingInputStream withDoctype = new CloseTrackingInputStream(doctype);
    assertThrows(MarkLogicIOException.class, () -> HandleAccessor.receiveContent(handle, withDoctype));
    assertTrue(withDoctype.closed, "DOCTYPE response stream must be closed");

    CloseTrackingInputStream malformed = new CloseTrackingInputStream("<" + root + ">");
    assertThrows(MarkLogicIOException.class, () -> HandleAccessor.receiveContent(handle, malformed));
    assertTrue(malformed.closed, "malformed response stream must be closed");
  }

  private static class CloseTrackingInputStream extends ByteArrayInputStream {
    private boolean closed;

    CloseTrackingInputStream(String xml) {
      super(xml.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void close() throws IOException {
      closed = true;
      super.close();
    }
  }
}
