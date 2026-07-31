<?xml version="1.0" encoding="UTF-8"?>
<!--
  Transformation du format source (export brut de l'éditeur) vers la forme
  pivot interne.

  Pourquoi XSLT et pas du mapping Java : le format source change au gré des
  fournisseurs de contenu. Isoler la traduction dans une feuille de style
  permet de la faire évoluer sans recompiler ni redéployer l'application,
  et de la faire relire par des non-développeurs du métier.

  XSLT 3.0, exécuté par Saxon-HE. Le JDK ne fournit que XSLT 1.0.
-->
<xsl:stylesheet version="3.0"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:xs="http://www.w3.org/2001/XMLSchema"
                xmlns:ld="urn:fr:sibony:legaldoc"
                exclude-result-prefixes="xs ld">

  <xsl:output method="xml" indent="no" encoding="UTF-8" omit-xml-declaration="yes"/>

  <!-- XSLT 3.0 : tout noeud non explicitement traité est ignoré, plutôt que
       recopié par la règle par défaut. Évite les fuites de balisage source. -->
  <xsl:mode on-no-match="shallow-skip"/>

  <xsl:strip-space elements="*"/>

  <!--
    Construit la référence officielle à partir de la formation, de la date et
    du numéro. Exemple : "CE, 12 mars 2024, n° 456789".
  -->
  <xsl:function name="ld:reference" as="xs:string">
    <xsl:param name="formation" as="xs:string"/>
    <xsl:param name="date" as="xs:string"/>
    <xsl:param name="numero" as="xs:string"/>

    <xsl:variable name="sigle" as="xs:string" select="ld:sigle($formation)"/>
    <xsl:variable name="dateLisible" as="xs:string" select="ld:date-francaise($date)"/>

    <xsl:sequence select="
      string-join(
        (
          $sigle,
          $dateLisible,
          concat('n° ', normalize-space($numero))
        )[. != ''],
        ', '
      )"/>
  </xsl:function>

  <!-- Sigle usuel de la juridiction, pour une référence compacte. -->
  <xsl:function name="ld:sigle" as="xs:string">
    <xsl:param name="formation" as="xs:string"/>
    <xsl:variable name="f" as="xs:string" select="lower-case(normalize-space($formation))"/>
    <xsl:sequence select="
      if (contains($f, 'conseil') and contains($f, 'tat')) then 'CE'
      else if (contains($f, 'cassation')) then 'Cass'
      else if (contains($f, 'constitutionnel')) then 'CC'
      else if (contains($f, 'appel')) then 'CA'
      else if (contains($f, 'administratif')) then 'TA'
      else normalize-space($formation)"/>
  </xsl:function>

  <!--
    Noms de mois en clair.

    Pourquoi ne pas utiliser format-date(..., 'fr', ...) : Saxon-HE n'embarque
    pas les paquets de localisation. Il retombe silencieusement sur l'anglais en
    préfixant le résultat de "[Language: en]", ce qui pollue la référence. La
    localisation complète n'existe que dans les éditions payantes. Une table
    explicite est déterministe et donne le même résultat partout.
  -->
  <xsl:variable name="ld:mois" as="xs:string+" select="
    ('janvier', 'février', 'mars', 'avril', 'mai', 'juin',
     'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre')"/>

  <!--
    Date ISO vers date française lisible. Renvoie une chaîne vide si la date
    est absente ou illisible : un document sans date reste ingérable.
  -->
  <xsl:function name="ld:date-francaise" as="xs:string">
    <xsl:param name="date" as="xs:string"/>
    <xsl:choose>
      <xsl:when test="$date castable as xs:date">
        <xsl:variable name="d" as="xs:date" select="xs:date($date)"/>
        <xsl:sequence select="
          string-join((
            string(day-from-date($d)),
            $ld:mois[month-from-date($d)],
            string(year-from-date($d))
          ), ' ')"/>
      </xsl:when>
      <xsl:otherwise>
        <xsl:sequence select="''"/>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:function>

  <xsl:template match="/decision">
    <document>
      <reference>
        <xsl:value-of select="ld:reference(
          string(entete/formation),
          string(entete/dateDecision),
          string(entete/numero))"/>
      </reference>
      <juridiction>
        <xsl:value-of select="normalize-space(entete/formation)"/>
      </juridiction>
      <date>
        <xsl:value-of select="normalize-space(entete/dateDecision)"/>
      </date>
      <titre>
        <xsl:value-of select="normalize-space(intitule)"/>
      </titre>
      <texte>
        <!-- Les paragraphes sont aplatis en un texte continu : la mise en forme
             source n'a pas de valeur pour l'indexation en aval. -->
        <xsl:value-of select="
          string-join(
            for $p in contenu/paragraphe return normalize-space($p),
            ' '
          )"/>
      </texte>
    </document>
  </xsl:template>

</xsl:stylesheet>
