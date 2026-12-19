/*
	***** BEGIN LICENSE BLOCK *****

	Copyright (c) 2026  Zotero
						Center for History and New Media
						George Mason University, Fairfax, Virginia, USA
						http://zotero.org

	Zotero is free software: you can redistribute it and/or modify
	it under the terms of the GNU Affero General Public License as published by
	the Free Software Foundation, either version 3 of the License, or
	(at your option) any later version.

	Zotero is distributed in the hope that it will be useful,
	but WITHOUT ANY WARRANTY; without even the implied warranty of
	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
	GNU Affero General Public License for more details.

	You should have received a copy of the GNU Affero General Public License
	along with Zotero.  If not, see <http://www.gnu.org/licenses/>.

	***** END LICENSE BLOCK *****
*/

package org.zotero.integration.ooo.comp;

import com.sun.star.beans.XPropertySet;
import com.sun.star.container.XNameContainer;
import com.sun.star.container.XNamed;
import com.sun.star.lang.XComponent;
import com.sun.star.text.XFormField;
import com.sun.star.text.XTextContent;
import com.sun.star.text.XTextField;
import com.sun.star.text.XTextRange;
import com.sun.star.uno.UnoRuntime;

/**
 * A Zotero field stored as a Word field (a LibreOffice fieldmark), which survives saving as .docx.
 * The code is kept in the field command, in the format of the Zotero Word plugin.
 */
public class Fieldmark extends ReferenceMark {
	static final String FIELD_TYPE = "vnd.oasis.opendocument.field.UNHANDLED";
	static final String CODE_PARAMETER = "vnd.oasis.opendocument.field.code";

	private String fieldCode;

	public Fieldmark(Document aDoc, XNamed aMark, String aName) throws IllegalArgumentException {
		super(aDoc, aMark, aName);
		isDisposable = true;
		fieldCode = getFieldCode(aMark);
	}

	/**
	 * Gets the command of a Word field, or "" if aMark is not a Word field
	 */
	static String getFieldCode(Object aMark) {
		XFormField formField = UnoRuntime.queryInterface(XFormField.class, aMark);
		if (formField == null || !FIELD_TYPE.equals(formField.getFieldType())) return "";
		try {
			return (String) formField.getParameters().getByName(CODE_PARAMETER);
		} catch (Exception e) {
			return "";
		}
	}

	/**
	 * Wraps a range in a Word field. The text of the range, with its formatting, becomes the field result.
	 * @param code Zotero code, without prefix
	 */
	static XNamed insert(Document doc, XTextRange range, String name, String code) throws Exception {
		String text = range.getString();
		XNamed mark = UnoRuntime.queryInterface(XNamed.class,
				doc.docFactory.createInstance("com.sun.star.text.Fieldmark"));
		if (name != null) mark.setName(name);
		// Without this LibreOffice moves the text into the field command. The property is not in
		// the API reference, but LibreOffice's ODF import has used it since 7.5.
		UnoRuntime.queryInterface(XPropertySet.class, mark).setPropertyValue("PrivateSeparatorAtStart", true);
		UnoRuntime.queryInterface(XTextContent.class, mark).attach(range);
		if (!UnoRuntime.queryInterface(XTextField.class, mark).getPresentation(false).equals(text)) {
			// The property was ignored: removing the field leaves the text as it was
			UnoRuntime.queryInterface(XComponent.class, mark).dispose();
			throw new Exception("This version of LibreOffice cannot create Word fields");
		}
		XFormField formField = UnoRuntime.queryInterface(XFormField.class, mark);
		formField.setFieldType(FIELD_TYPE);
		formField.getParameters().insertByName(CODE_PARAMETER, toFieldCode(code));
		return mark;
	}

	private static String toFieldCode(String code) {
		// Same format as the Zotero Word plugin, which needs the leading space
		return Document.PREFIXES[2] + code + " ";
	}

	public String getCode() throws Exception {
		for (String prefix : Document.PREFIXES) {
			int index = fieldCode.indexOf(prefix);
			if (index != -1) {
				return fieldCode.substring(index + prefix.length()).trim();
			}
		}
		throw new Exception("Invalid code prefix");
	}

	public void setCode(String code) throws Exception {
		fieldCode = toFieldCode(code);
		XNameContainer parameters = UnoRuntime.queryInterface(XFormField.class, named).getParameters();
		parameters.replaceByName(CODE_PARAMETER, fieldCode);
	}

	public String getText() throws Exception {
		return UnoRuntime.queryInterface(XTextField.class, named).getPresentation(false);
	}

	public void setText(String textString, boolean isRich) throws Exception {
		// Replace plain text, and reattachMark() wraps the new text in a new field
		removeCode();
		super.setText(textString, isRich);
	}

	public XTextRange removeCode() throws Exception {
		// A copy of the range stays valid when the field is removed
		range = text.createTextCursorByRange(range);
		((XComponent) UnoRuntime.queryInterface(XComponent.class, textContent)).dispose();
		return range;
	}

	protected void prepareMultiline() throws Exception {}

	protected void reattachMark() throws Exception {
		named = insert(doc, range, rawCode, getCode());
		textContent = UnoRuntime.queryInterface(XTextContent.class, named);
	}
}
