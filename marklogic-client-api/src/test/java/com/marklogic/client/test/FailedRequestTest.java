/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.test;

import com.marklogic.client.*;
import com.marklogic.client.admin.QueryOptionsManager;
import com.marklogic.client.document.XMLDocumentManager;
import com.marklogic.client.impl.FailedRequest;
import com.marklogic.client.impl.XmlFactories;
import com.marklogic.client.io.Format;
import com.marklogic.client.io.StringHandle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class FailedRequestTest {
  private static final Logger logger = LoggerFactory.getLogger(FailedRequestTest.class);

  @Test
  public void testFailedRequest()
  throws FailedRequestException, ForbiddenUserException, ResourceNotFoundException, ResourceNotResendableException, XMLStreamException
  {
    Common.connectRestAdmin();
    QueryOptionsManager mgr = Common.restAdminClient.newServerConfigManager()
      .newQueryOptionsManager();

    try {
      mgr.writeOptions("testempty", new StringHandle("<options xmlns=\"http://marklogic.com/appservices/search\"/>"));
//      assertFalse( true);
    } catch (ForbiddenUserException e) {
      assertEquals(
          "Local message: User is not allowed to write /config/query. Server Message: You do not have permission to this method and URL.",
          e.getMessage());
      assertEquals(403, e.getServerStatusCode());
      assertEquals("Forbidden", e.getServerStatus());
    }
    mgr = Common.restAdminClient.newServerConfigManager().newQueryOptionsManager();

    Common.restAdminClient.newServerConfigManager().setQueryOptionValidation(true);

    Common.propertyWait();

    StringWriter xml = new StringWriter();
    XMLStreamWriter xsw = XMLOutputFactory.newInstance().createXMLStreamWriter(xml);
    xsw.writeStartDocument();
    xsw.writeStartElement("options");
      xsw.writeDefaultNamespace("http://marklogic.com/appservices/search");
      xsw.writeStartElement("constraint");
        xsw.writeAttribute("name", "blah");
        xsw.writeStartElement("collection");
          xsw.writeAttribute("prefix", "S");
          xsw.writeAttribute("facet", "false");
        xsw.writeEndElement();//"collection"
      xsw.writeEndElement();//"constraint"
      xsw.writeStartElement("constraint");
        xsw.writeAttribute("name", "blah");
        xsw.writeStartElement("collection");
          xsw.writeAttribute("prefix", "D");
          xsw.writeAttribute("facet", "false");
        xsw.writeEndElement();//"collection"
      xsw.writeEndElement();//"constraint"
    xsw.writeEndElement(); //"http://marklogic.com/appservices/search", "options"
    xsw.writeEndDocument();

    logger.debug(xml.toString());
    try {
      mgr.writeOptions("testempty", new StringHandle(xml.toString()));
//      assertFalse( true);
    } catch (FailedRequestException e) {
      assertEquals(
        "Local message: /config/query write failed: Bad Request. Server Message: RESTAPI-INVALIDCONTENT: (err:FOER0000) Invalid content: Operation results in invalid Options: Operator or constraint name \"blah\" is used more than once (must be unique).",
        e.getMessage());
      assertEquals(400, e.getServerStatusCode());
      assertEquals("Bad Request", e.getServerStatus());
      assertEquals("RESTAPI-INVALIDCONTENT", e.getServerMessageCode());
    }

  }

  @Test
  public void testFailedRequestParsing() {
    DatabaseClient client = Common.connect();
    XMLDocumentManager docMgr = client.newXMLDocumentManager();
    try {
      docMgr.write("/failed.xml", new StringHandle("{\"json\":\"object\"}").withFormat(Format.XML));
      fail("Invalid call succeeded");
    } catch (MarkLogicServerException e) {
      assertEquals(400, e.getServerStatusCode());
      assertEquals("Bad Request", e.getServerStatus());
      assertEquals("XDMP-DOCROOTTEXT", e.getServerMessageCode());
      assertEquals("XDMP-DOCROOTTEXT: Invalid root text \"{&quot;json&quot;:&quot;object&quot;}\" at  line 1", e.getServerMessage());
      assertNull(e.getServerStackTrace());
    } catch (Exception e) {
      fail("Call failed with unexpected exception: "+e.getMessage());
    }
  }

  @Test
  public void testNullFailedRequestInFailedRequestException() {
    FailedRequestException e = new FailedRequestException("test", (FailedRequest) null);
    assertEquals("test", e.getMessage());
    assertEquals(-1, e.getServerStatusCode());
    assertNull(e.getServerStatus());
    assertNull(e.getServerMessageCode());
    assertNull(e.getServerMessage());
    assertNull(e.getServerStackTrace());
  }

  @Test
  public void testFailedRequestParsingIsIndependentOfSharedFactoryConfiguration() {
    DocumentBuilderFactory sharedFactory = XmlFactories.getDocumentBuilderFactory();
    boolean namespaceAware = sharedFactory.isNamespaceAware();
    try {
      sharedFactory.setNamespaceAware(false);
      String xml = "<error xmlns=\"http://marklogic.com/xdmp/error\">" +
        "<status-code>400</status-code><status>Bad Request</status>" +
        "<message-code>RESTAPI-INVALIDCONTENT</message-code><message>Invalid content</message></error>";

      FailedRequest failure = FailedRequest.getFailedRequest(400, "application/xml",
        new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

      assertEquals(400, failure.getStatusCode());
      assertEquals("Bad Request", failure.getStatus());
      assertEquals("RESTAPI-INVALIDCONTENT", failure.getMessageCode());
      assertEquals("Invalid content", failure.getMessage());
    } finally {
      sharedFactory.setNamespaceAware(namespaceAware);
    }
  }

  @Test
  public void testErrorResponseDoesNotExpandDoctypeEntities() {
    String xml = "<!DOCTYPE error [<!ENTITY x 'EXPANDED'>]>" +
      "<error xmlns=\"http://marklogic.com/xdmp/error\"><message>&x;</message></error>";

    FailedRequest failure = FailedRequest.getFailedRequest(400, "application/xml",
      new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

    assertEquals(400, failure.getStatusCode());
    assertNotNull(failure.getMessage());
    assertFalse(failure.getMessage().contains("EXPANDED"));
  }

  @Test
  public void testErrorResponseDoesNotExpandExternalEntities(@TempDir Path directory) throws IOException {
    Path secret = directory.resolve("entity.txt");
    Files.writeString(secret, "EXTERNAL_ENTITY_CONTENT", StandardCharsets.UTF_8);
    String xml = "<!DOCTYPE error [<!ENTITY x SYSTEM \"" + secret.toUri() + "\">]>" +
      "<error xmlns=\"http://marklogic.com/xdmp/error\"><message>&x;</message></error>";

    FailedRequest failure = FailedRequest.getFailedRequest(400, "application/xml",
      new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

    assertEquals(400, failure.getStatusCode());
    assertNotNull(failure.getMessage());
    assertFalse(failure.getMessage().contains("EXTERNAL_ENTITY_CONTENT"));
  }
}
