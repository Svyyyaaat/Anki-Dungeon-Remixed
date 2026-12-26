/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.services.updates;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Net;
import com.watabou.noosa.Game;
import com.watabou.utils.Bundle;
import com.watabou.utils.DeviceCompat;

import java.io.IOException;
import java.util.Locale;

import javax.net.ssl.SSLProtocolException;

public class GitHubUpdates extends UpdateService {

	//the newest proper release, never a test build
	private static final String LATEST = "https://api.github.com/repos/Svyyyaaat/CramDungeon/releases/latest";
	private static final int TIMEOUT = 15_000;

	//the files of a release always have the same names, see .github/workflows/release.yml
	private static String fileName(){
		if (DeviceCompat.isAndroid()) return "CramDungeon-Android.apk";
		if (DeviceCompat.isDesktop()) {
			String system = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			if (system.contains("windows")) return "CramDungeon-Windows.zip";
			if (system.contains("linux"))   return "CramDungeon-Linux.tar.gz";
		}
		return null;
	}

	@Override
	public boolean supportsUpdatePrompts() {
		return true;
	}

	@Override
	public boolean supportsBetaChannel() {
		return false;
	}

	@Override
	public void checkForUpdate(boolean useMetered, boolean includeBetas, UpdateResultCallback callback) {

		if (!useMetered && !Game.platform.connectedToUnmeteredNetwork()){
			callback.onConnectionFailed();
			return;
		}

		Net.HttpRequest httpGet = new Net.HttpRequest(Net.HttpMethods.GET);
		httpGet.setUrl(LATEST);
		httpGet.setTimeOut(TIMEOUT);
		httpGet.setHeader("Accept", "application/vnd.github+json");

		Gdx.net.sendHttpRequest(httpGet, new Net.HttpResponseListener() {
			@Override
			public void handleHttpResponse(Net.HttpResponse httpResponse) {
				try {
					int status = httpResponse.getStatus().getStatusCode();
					if (status == 404){
						//nothing was released yet
						callback.onNoUpdateFound();
						return;
					} else if (status != 200){
						//e.g. 403: only 60 requests an hour are answered per address, and many phones can share one
						Game.reportException( new IOException("GitHub answered " + status + ", requests left: "
								+ httpResponse.getHeader("X-RateLimit-Remaining")) );
						callback.onConnectionFailed();
						return;
					}

					Bundle release = Bundle.read( httpResponse.getResultAsStream() );
					if (Versions.isNewer(release.getString("tag_name"), Game.version)){
						callback.onUpdateAvailable(update(release));
					} else {
						callback.onNoUpdateFound();
					}
				} catch (Exception e) {
					Game.reportException( e );
					callback.onConnectionFailed();
				}
			}

			@Override
			public void failed(Throwable t) {
				//Failure in SSL handshake, possibly because GitHub requires TLS 1.2+.
				// Often happens for old OS versions with outdated security protocols.
				// Future update attempts won't work anyway, so just pretend nothing was found.
				if (t instanceof SSLProtocolException){
					callback.onNoUpdateFound();
				} else {
					Game.reportException(t);
					callback.onConnectionFailed();
				}
			}

			@Override
			public void cancelled() {
				callback.onConnectionFailed();
			}
		});

	}

	private static AvailableUpdateData update( Bundle release ){
		AvailableUpdateData update = new AvailableUpdateData();
		update.versionName = Versions.numbers(release.getString("tag_name"));
		update.desc = release.getString("body");
		update.URL = release.getString("html_url");

		String name = fileName();
		for (Bundle asset : release.getBundleArray("assets")){
			if (asset.getString("name").equals(name)){
				update.fileName = name;
				update.fileURL = asset.getString("browser_download_url");
				update.fileSize = asset.getLong("size");
				String digest = asset.getString("digest");
				if (digest.startsWith("sha256:")) update.fileSHA256 = digest.substring("sha256:".length());
			}
		}
		return update;
	}

	@Override
	public void initializeUpdate(AvailableUpdateData update) {
		Game.platform.openURI( update.URL );
	}

	@Override
	public boolean supportsReviews() {
		return false;
	}

	@Override
	public void initializeReview(ReviewResultCallback callback) {
		//does nothing, no review functionality here
		callback.onComplete();
	}

	@Override
	public void openReviewURI() {
		//does nothing
	}
}
