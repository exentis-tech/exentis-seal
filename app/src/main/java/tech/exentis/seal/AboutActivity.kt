package tech.exentis.seal

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView

/** Developer, legal and support information. */
class AboutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        val version = packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<TextView>(R.id.about_version).text = getString(R.string.about_version, version)

        link(R.id.row_website, R.string.url_website)
        link(R.id.row_source, R.string.url_source)
        link(R.id.row_issue, R.string.url_issues)
        link(R.id.row_privacy, R.string.url_privacy)
        findViewById<View>(R.id.row_license).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.about_license)
                .setMessage(R.string.license_text)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        findViewById<View>(R.id.about_back).setOnClickListener { finish() }
    }

    private fun link(viewId: Int, urlRes: Int) {
        findViewById<View>(viewId).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(urlRes))))
            } catch (e: Exception) {
            }
        }
    }
}
