package com.fun4l.langrot_backend;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs work in the background, never twice at the same time. */
public class BackgroundJob {

	private static final Logger log = LoggerFactory.getLogger(BackgroundJob.class);

	private final String name;

	private final Runnable work;

	private boolean running;

	private boolean requested;

	public BackgroundJob(String name, Runnable work) {
		this.name = name;
		this.work = work;
	}

	public synchronized boolean isRunning() {
		return running;
	}

	/** If it is already running, it runs once more afterwards, so that nothing new is missed. */
	public synchronized void start() {
		requested = true;
		if (!running) {
			running = true;
			Thread.ofVirtual().name(name).start(this::run);
		}
	}

	private void run() {
		while (takeRequest()) {
			try {
				work.run();
			}
			catch (RuntimeException e) {
				log.error("The background job {} failed", name, e);
			}
		}
	}

	private synchronized boolean takeRequest() {
		running = requested;
		requested = false;
		return running;
	}

}
