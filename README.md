# Goobi workflow Plugin: goobi-plugin-step-file-delivery

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://goobi.io/logo_goobi_workflow_dark.png">
  <img src="https://goobi.io/logo_goobi_workflow.png" align="right" alt="Plugin for Goobi workflow" width="240" height="132" hspace="20" vspace="10">
</picture>

This is a set of multiple Step plugins for Goobi workflow which are delivering files for the Leiden University Library e.g. to Islandora or to users.

This is a plugin for Goobi workflow, the open source workflow tracking software for digitisation projects. More information about Goobi workflow is available under https://goobi.io. If you want to get in touch with the user community simply go to https://community.goobi.io.

## Plugin details

More information about the functionality of this plugin and the complete documentation can be found in the central documentation area at https://docs.goobi.io

Detail                      | Description
--------------------------- | ----------------------
**Plugin identifier**       | -
**Plugin type**             | step
**Licence**                 | GPL 2.0 or newer
**Documentation (German)**  | This plugin is not yet documented.
**Documentation (English)** | This plugin is not yet documented.

## Configuration

The plugins are configured in the files `plugin_FileDeliveryWithMetsPlugin.xml`, `plugin_FileDeliveryWithoutMetsPlugin.xml` and
`plugin_FileDeliveryIslandora.xml` in the Goobi config folder. Examples can be found in the folder `install`.

If the process property `format` is `PDF`, the plugins create a pdf file. It is created directly by the content server library within
Goobi workflow, no request to the REST api or to a content server is sent.

Plugin                        | Source of the pdf
----------------------------- | ------------------------------------------------------------------------------------------
`FileDeliveryWithMetsPlugin`  | The METS file of the process, with the images of the folder configured in `imageFolder`
`FileDeliveryWithoutMetsPlugin` | All images of the folder configured in `imageFolder`, with 150 dpi in grayscale
`FileDeliveryIslandora`       | All images of the folder configured in `imageFolder`, with 150 dpi in grayscale

`FileDeliveryWithMetsPlugin` delivers the pdf. For other formats it delivers a zip archive containing all files of the folder configured
in `zipFolder`.

`FileDeliveryWithoutMetsPlugin` always delivers a zip archive containing all files of the folder configured in `zipFolder`. If the format
is `PDF`, the pdf is added to the archive. It is stored as `<process title>.pdf` in the folder configured in `pdfFolder`. If this file
already exists, it is reused instead of creating a new pdf.

`FileDeliveryIslandora` works like `FileDeliveryWithoutMetsPlugin`, with the folder `customer_tif` as default.

### Folder parameters

All folder parameters may contain Goobi variables, which are replaced, e.g.:

Value             | Folder
----------------- | -----------------------------------------------------------------------
`{tifpath}`       | The media folder of the process
`{origpath}`      | The master folder of the process
`{folder.xyz}`    | The folder configured as `process.folder.images.xyz` in `goobi_config.properties`
`{imagepath}/abc` | The folder `abc` within the images folder of the process

Parameter     | Plugins                   | Used for                                     | Default
------------- | ------------------------- | -------------------------------------------- | ---------------------------------------------
`imageFolder` | all                       | The images of the pdf (format `PDF` only)    | WithMets: `{tifpath}`, WithoutMets: `{imagepath}/pimped_pdf`, Islandora: `{imagepath}/customer_tif`
`pdfFolder`   | WithoutMets, Islandora    | Storing and reusing the pdf (format `PDF` only) | the value of `imageFolder`
`zipFolder`   | all                       | The files delivered in the zip archive       | WithMets: `{tifpath}`. WithoutMets: the value of `imageFolder` for format `PDF`, `{tifpath}` otherwise. Islandora: the value of `imageFolder`

`imageFolder` and `zipFolder` must exist and contain images or pdf files, otherwise the delivery fails with an error message. `pdfFolder`
is created if it does not exist.

```xml
<imageFolder>{imagepath}/pimped_pdf</imageFolder>
<pdfFolder>{imagepath}/delivery_pdf</pdfFolder>
<zipFolder>{tifpath}</zipFolder>
```

## Goobi details

Goobi workflow is an open source web application to manage small and large digitisation projects mostly in cultural heritage institutions all around the world. More information about Goobi can be found here:

Detail                      | Description
--------------------------- | ---------------------------
**Goobi web site**          | https://www.goobi.io
**Goobi community**         | https://community.goobi.io
**Goobi documentation**     | https://docs.goobi.io

## Development

This plugin was developed by intranda. If you have any issues, feedback, question or if you are looking for more information about Goobi workflow, Goobi viewer and all our other developments that are used in digitisation projects please get in touch with us.  

Contact                     | Details
--------------------------- | ----------------------------------------------------
**Company name**            | intranda GmbH
**Address**                 | Bertha-von-Suttner-Str. 9, 37085 Göttingen, Germany
**Web site**                | https://www.intranda.com
